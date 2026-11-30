import QtQuick
import QtQuick.Window
import org.kde.layershell as Layer
Window {
    readonly property var alvo: Qt.application.screens.find(s => s.name === "HDMI-A-1")
    screen: alvo || Qt.application.screens[0]
    visible: false
    Component.onCompleted: { if (alvo) show() }
    onAlvoChanged: visible = !!alvo
    width: 20
    height: 27
    color: "transparent"
    flags: Qt.FramelessWindowHint | Qt.WindowTransparentForInput | Qt.WindowDoesNotAcceptFocus
    Layer.Window.scope: "jgzin-island"
    Layer.Window.anchors: Layer.Window.AnchorTop
    Layer.Window.screen: alvo || Qt.application.screens[0]
    Layer.Window.layer: Layer.Window.LayerTop
    Layer.Window.keyboardInteractivity: Layer.Window.KeyboardInteractivityNone
    Rectangle { anchors.bottom: parent.bottom; width: 20; height: 20; radius: 10; color: "black" }
}
