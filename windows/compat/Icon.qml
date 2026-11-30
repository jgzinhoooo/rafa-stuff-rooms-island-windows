import QtQuick
import QtQuick.Effects

Item {
    id: root
    property string source
    property bool isMask: false
    property color color: "white"

    readonly property var imageSources: ({
        "com.discordapp.Discord": Qt.resolvedUrl("../icons/discord.svg"),
        "com.valvesoftware.Steam": Qt.resolvedUrl("../icons/steam.svg"),
        "system-file-manager": Qt.resolvedUrl("../icons/folder.svg"),
        "media-skip-backward-symbolic": Qt.resolvedUrl("../icons/prev.svg"),
        "media-skip-forward-symbolic": Qt.resolvedUrl("../icons/next.svg"),
        "media-playback-pause-symbolic": Qt.resolvedUrl("../icons/pause.svg"),
        "media-playback-start-symbolic": Qt.resolvedUrl("../icons/play.svg"),
        "view-media-playlist": Qt.resolvedUrl("../icons/playlist.svg"),
        "media-playlist-repeat": Qt.resolvedUrl("../icons/repeat.svg"),
        "audio-input-microphone-symbolic": Qt.resolvedUrl("../icons/mic.svg"),
        "camera-web-symbolic": Qt.resolvedUrl("../icons/camera.svg")
    })

    readonly property string resolvedImage: source.indexOf(".svg") >= 0
        ? source
        : (imageSources[source] || Qt.resolvedUrl("../icons/unknown.svg"))

    Image {
        id: iconImage
        anchors.fill: parent
        source: root.resolvedImage
        sourceSize: Qt.size(Math.max(64, Math.ceil(width * 3)), Math.max(64, Math.ceil(height * 3)))
        fillMode: Image.PreserveAspectFit
        smooth: true
        mipmap: true
        visible: !root.isMask
    }

    MultiEffect {
        anchors.fill: iconImage
        source: iconImage
        visible: root.isMask
        colorization: 1.0
        colorizationColor: root.color
    }
}
