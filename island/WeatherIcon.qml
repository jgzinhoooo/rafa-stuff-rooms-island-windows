import QtQuick
Item {
    property string iconName: "cloud"
    VectorIcon {
        anchors.fill: parent
        name: ({
            "storm": "storm",
            "thunder": "storm",
            "wind": "wind",
            "snow": "snow",
            "rain": "rain",
            "fog": "fog",
            "cloud": "cloud",
            "partly-cloudy": "partly-cloudy",
            "sunny": "sunny",
            "moon": "moon"
        })[parent.iconName] || "cloud"
    }
}
