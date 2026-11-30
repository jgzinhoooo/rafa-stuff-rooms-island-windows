import QtQuick
Item {
    property string name: "unknown"
    property bool smooth: true
    Image {
        anchors.fill: parent
        source: Qt.resolvedUrl("icons/" + (parent.name || "unknown") + ".svg")
        fillMode: Image.PreserveAspectFit
        sourceSize: Qt.size(Math.max(64, Math.ceil(width * 3)), Math.max(64, Math.ceil(height * 3)))
        smooth: parent.smooth
        mipmap: true
    }
}
