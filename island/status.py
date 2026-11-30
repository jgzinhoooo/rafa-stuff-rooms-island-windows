import json, pathlib, subprocess as sp, sys
import os
os.environ["LC_ALL"]="C.UTF-8"
def cmd(*args):
    try:
        return sp.check_output(args,timeout=2,stderr=sp.DEVNULL,text=True).strip()
    except (OSError,sp.SubprocessError): return ''
def rows(kind):
    return json.loads(cmd('pactl','-f','json','list',kind) or '[]')
def prop(p,key):
    return p.get('properties',{}).get(key,'')
def discord(p):
    return 'discord' in ' '.join(prop(p,k) for k in ('application.name','application.process.binary','application.id','pipewire.access.portal.app_id')).lower()
def captures():
    return [r for r in rows('source-outputs') if not r.get('corked')]
def player_data(p,key):
    raw=cmd('busctl','--user','--json=short','get-property',p,'/org/mpris/MediaPlayer2','org.mpris.MediaPlayer2.Player',key)
    return json.loads(raw)['data'] if raw else None

def players():
    return [line.split()[0] for line in cmd('busctl','--user','--no-pager','--no-legend','list').splitlines() if line.startswith('org.mpris.MediaPlayer2.')]

def cover(url):
    from urllib.parse import urlsplit,unquote
    path=pathlib.Path(unquote(urlsplit(url).path))
    if not url.startswith('file:///tmp/.com.google.Chrome.') or path.parent!=pathlib.Path('/tmp') or path.exists():return url
    for row in cmd('flatpak','ps','--columns=application,child-pid').splitlines():
        parts=row.split()
        if len(parts)==2 and parts[0]=='com.google.Chrome' and parts[1].isdigit():
            image=pathlib.Path('/proc')/parts[1]/'root/tmp'/path.name
            if image.is_file():return image.as_uri()
    return ''

def thermal_sample():
    sample = {}
    try:
        ticks = list(map(int, pathlib.Path('/proc/stat').read_text().splitlines()[0].split()[1:9]))
        for sensor in pathlib.Path('/sys/class/hwmon').glob('hwmon*/temp1_label'):
            if sensor.read_text().strip().startswith('Package id'):
                temp = int(sensor.with_name('temp1_input').read_text()) / 1000
                sample['CPU'] = dict(temp=temp, ticks=sum(ticks), idle=sum(ticks[3:5]))
                break
    except (OSError, ValueError, IndexError):
        pass
    raw = cmd('nvidia-smi','--query-gpu=temperature.gpu,utilization.gpu','--format=csv,noheader,nounits')
    try:
        temp, usage = map(float, raw.splitlines()[0].split(','))
        sample['GPU'] = dict(temp=temp, usage=usage)
    except (IndexError, ValueError):
        pass
    return sample

def state():
    media={}
    for p in players():
        playback=player_data(p,'PlaybackStatus')
        if playback not in ('Playing','Paused'):continue
        meta={k:v['data'] for k,v in (player_data(p,'Metadata') or {}).items()}
        if not meta.get('xesam:title'):continue
        if not media or playback=='Playing':
            media=dict(service=p,playing=playback=='Playing',title=meta['xesam:title'],artist=', '.join(meta.get('xesam:artist',[])),art=cover(meta.get('mpris:artUrl','')))
            position=player_data(p,'Position')
            media.update(position=position/1000000 if isinstance(position,int) else -1,length=meta.get('mpris:length',0)/1000000)
            props=cmd('busctl','--user','introspect',p,'/org/mpris/MediaPlayer2','org.mpris.MediaPlayer2.Player')
            if any(line.strip().startswith('.LoopStatus ') and 'writable' in line for line in props.splitlines()):
                media['loop']=player_data(p,'LoopStatus')
        if playback=='Playing':break
    bats=[b for b in pathlib.Path('/sys/class/power_supply').glob('BAT*') if (b/'capacity').exists()]
    battery=int((bats[0]/'capacity').read_text()) if bats else -1
    low=bool(bats and battery<=20 and (bats[0]/'status').read_text().strip()=='Discharging')
    sinks=rows('sinks')
    phones=[r['description'] for r in sinks if r['name'].startswith('bluez')]
    mic=captures()
    calls=[r for r in mic if discord(r)]
    nodes=json.loads(cmd('pw-dump') or '[]')
    screen=any(n.get('info',{}).get('state')=='running' and p.get('media.class')=='Video/Source' and ('screencast' in str(p.get('node.name','')).lower() or 'xdpw' in str(p.get('node.name','')).lower()) for n in nodes if (p:=n.get('info',{}).get('props',{})))
    camera = any(n.get('info', {}).get('state') == 'running'
                 and props.get('media.class') == 'Video/Source'
                 and props.get('device.api') in ('v4l2', 'libcamera')
                 for n in nodes if (props := n.get('info', {}).get('props', {})))
    monitors = {str(source['index']) for source in rows('sources')
                if source.get('name','').endswith('.monitor')}
    microphone = any(not stream.get('mute') and str(stream.get('source')) not in monitors for stream in mic)
    return dict(camera=camera,microphone=microphone,thermal=thermal_sample(),media=media,battery=battery,low=low,phones=', '.join(phones),mute='yes' in cmd('pactl','get-sink-mute','@DEFAULT_SINK@'),call=bool(calls),micMuted=bool(calls and all(r['mute'] for r in calls)),audio=bool([r for r in mic if not discord(r)]),screen=screen)
def action(a,p):
    if a in ('PlayPause','Next','Previous') and p in players(): cmd('busctl','--user','call',p,'/org/mpris/MediaPlayer2','org.mpris.MediaPlayer2.Player',a)
    elif a=='loop' and p in players():
        current=player_data(p,'LoopStatus')
        if current in ('None','Track','Playlist'):
            cmd('busctl','--user','set-property',p,'/org/mpris/MediaPlayer2','org.mpris.MediaPlayer2.Player','LoopStatus','s','None' if current=='Track' else 'Track')
    elif a in ('up','down','mute'):
        if a=='mute':cmd('wpctl','set-mute','@DEFAULT_AUDIO_SINK@','toggle')
        else:cmd('wpctl','set-volume','-l','1.0','@DEFAULT_AUDIO_SINK@','5%+' if a=='up' else '5%-')
    elif a=='mic':
        calls=[r for r in captures() if discord(r)]
        for r in calls:cmd('pactl','set-source-output-mute',str(r['index']),str(int(not all(x['mute'] for x in calls))))
    elif a=='speaker':
        outs=[r for r in rows('sink-inputs') if discord(r)]
        speakers=[r for r in rows('sinks') if any(k in str(r.get('active_port','')).lower() for k in ('speaker','alto-falante'))]
        if speakers:
            for r in outs:cmd('pactl','move-sink-input',str(r['index']),speakers[0]['name'])
    else:
        launch={'playlists':['flatpak','run','com.google.Chrome','--app=https://music.youtube.com/library/playlists'],'discord':['flatpak','run','com.discordapp.Discord'],'steam':['flatpak','run','com.valvesoftware.Steam'],'music':['gtk-launch','jgzin-youtube-music'],'files':['dolphin'],'share':['bluedevil-sendfile'],'audio':['systemsettings','kcm_pulseaudio'],'lock':['loginctl','lock-session']}
        if a in launch:sp.Popen(launch[a],stdin=sp.DEVNULL,stdout=sp.DEVNULL,stderr=sp.DEVNULL,start_new_session=True)
if __name__=='__main__':
    if len(sys.argv)>1:action(sys.argv[1],sys.argv[2] if len(sys.argv)>2 else '')
    else:print(json.dumps(state()))
