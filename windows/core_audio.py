"""Core Audio master controls for the Windows default playback endpoint."""

from contextlib import contextmanager
import ctypes
from ctypes import wintypes
import math
import os
from uuid import UUID


VOLUME_ACTIONS = ("volume_up", "volume_down", "volume_mute")


class _Guid(ctypes.Structure):
    _fields_ = [
        ("data1", wintypes.DWORD), ("data2", wintypes.WORD),
        ("data3", wintypes.WORD), ("data4", wintypes.BYTE * 8),
    ]


_DEVICE_ENUMERATOR = _Guid.from_buffer_copy(UUID("bcde0395-e52f-467c-8e3d-c4579291692e").bytes_le)
_IID_ENUMERATOR = _Guid.from_buffer_copy(UUID("a95664d2-9614-4f35-a746-de8db63617e6").bytes_le)
_IID_ENDPOINT_VOLUME = _Guid.from_buffer_copy(UUID("5cdf2c82-841e-4546-9722-0cf74078229a").bytes_le)
_CLSCTX_ALL = 23
_RPC_E_CHANGED_MODE = 0x80010106
_E_RENDER = 0
_E_MULTIMEDIA = 1

# COM method positions from mmdeviceapi.h and endpointvolume.h (including IUnknown).
_RELEASE = 2
_ACTIVATE = 3
_GET_DEFAULT_ENDPOINT = 4
_GET_MASTER_SCALAR = 9
_SET_MUTE = 14
_GET_MUTE = 15
_STEP = {"volume_up": 17, "volume_down": 18}


def _checked(result):
    if result < 0:
        raise OSError(f"Core Audio HRESULT 0x{result & 0xffffffff:08x}")


def _method(interface, index, restype, *argtypes):
    table = ctypes.cast(interface, ctypes.POINTER(ctypes.POINTER(ctypes.c_void_p))).contents
    return ctypes.WINFUNCTYPE(restype, ctypes.c_void_p, *argtypes)(table[index])


@contextmanager
def _default_endpoint():
    if os.name != "nt":
        raise OSError("Windows Core Audio unavailable")

    ole = ctypes.WinDLL("ole32")
    ole.CoInitializeEx.argtypes = (ctypes.c_void_p, wintypes.DWORD)
    ole.CoInitializeEx.restype = wintypes.LONG
    ole.CoUninitialize.argtypes = ()
    ole.CoUninitialize.restype = None
    ole.CoCreateInstance.argtypes = (
        ctypes.POINTER(_Guid), ctypes.c_void_p, wintypes.DWORD,
        ctypes.POINTER(_Guid), ctypes.POINTER(ctypes.c_void_p),
    )
    ole.CoCreateInstance.restype = wintypes.LONG
    initialized = ole.CoInitializeEx(None, 0)
    if initialized & 0xffffffff != _RPC_E_CHANGED_MODE:
        _checked(initialized)

    enumerator, device, volume = (ctypes.c_void_p() for _ in range(3))
    try:
        _checked(ole.CoCreateInstance(
            ctypes.byref(_DEVICE_ENUMERATOR), None, _CLSCTX_ALL,
            ctypes.byref(_IID_ENUMERATOR), ctypes.byref(enumerator),
        ))
        get_default = _method(
            enumerator, _GET_DEFAULT_ENDPOINT, wintypes.LONG, ctypes.c_int,
            ctypes.c_int, ctypes.POINTER(ctypes.c_void_p),
        )
        _checked(get_default(enumerator, _E_RENDER, _E_MULTIMEDIA, ctypes.byref(device)))
        activate = _method(
            device, _ACTIVATE, wintypes.LONG, ctypes.POINTER(_Guid), wintypes.DWORD,
            ctypes.c_void_p, ctypes.POINTER(ctypes.c_void_p),
        )
        _checked(activate(device, ctypes.byref(_IID_ENDPOINT_VOLUME), _CLSCTX_ALL, None, ctypes.byref(volume)))
        yield volume
    finally:
        for interface in (volume, device, enumerator):
            if interface:
                _method(interface, _RELEASE, wintypes.ULONG)(interface)
        if initialized >= 0:
            ole.CoUninitialize()


def _read_mute(volume):
    muted = wintypes.BOOL()
    get_mute = _method(volume, _GET_MUTE, wintypes.LONG, ctypes.POINTER(wintypes.BOOL))
    _checked(get_mute(volume, ctypes.byref(muted)))
    return bool(muted.value)


def _read_state(volume):
    scalar = ctypes.c_float()
    get_level = _method(volume, _GET_MASTER_SCALAR, wintypes.LONG, ctypes.POINTER(ctypes.c_float))
    _checked(get_level(volume, ctypes.byref(scalar)))
    if not math.isfinite(scalar.value):
        raise OSError("Invalid Core Audio endpoint level")
    level = min(100, max(0, round(scalar.value * 100)))
    return {"available": True, "level": level, "muted": _read_mute(volume)}


def volume_status():
    try:
        with _default_endpoint() as volume:
            return _read_state(volume)
    except OSError:
        return {"available": False, "level": 0, "muted": False}


def change_volume(action):
    with _default_endpoint() as volume:
        if action == "volume_mute":
            set_mute = _method(volume, _SET_MUTE, wintypes.LONG, wintypes.BOOL, ctypes.c_void_p)
            _checked(set_mute(volume, not _read_mute(volume), None))
        else:
            step = _method(volume, _STEP[action], wintypes.LONG, ctypes.c_void_p)
            _checked(step(volume, None))
        return _read_state(volume)
