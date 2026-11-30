import QtQuick
Item {
    property bool call: false
    signal openDiscord()
    function clear() { call = false }
}
