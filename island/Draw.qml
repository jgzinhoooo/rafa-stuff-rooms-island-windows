import QtQuick

Item {
    id: card
    property var game
    property var rows: []
    property int phase: 0
    property real scoreReveal: 1
    readonly property int capacity: Math.min(4, rows.length)
    readonly property int homeIndex: rows.findIndex(row => String(row.id) === String(game?.home.id))
    readonly property int awayIndex: rows.findIndex(row => String(row.id) === String(game?.away.id))
    readonly property int first: Math.max(0, Math.min(homeIndex, awayIndex))
    readonly property int last: Math.max(first, homeIndex, awayIndex)
    readonly property bool separate: last-first >= capacity
    function offset(index) {
        return 32 * Math.max(0, Math.min(rows.length-capacity, index))
    }
    property real scroll: 0
    onPhaseChanged: {
        tour.stop()
        scroll = 0
        if (phase === 3) tour.start()
    }
    SequentialAnimation {
        id: tour
        PauseAnimation { duration: 450 }
        NumberAnimation {
            target: card; property: "scroll"; to: card.offset(card.separate ? card.first-1 : card.first)
            duration: 850; easing.type: Easing.InOutCubic
        }
        PauseAnimation { duration: 1000 }
        NumberAnimation {
            target: card; property: "scroll"
            to: card.offset(card.separate ? card.last-1 : card.first)
            duration: card.separate ? 1250 : 0; easing.type: Easing.InOutCubic
        }
    }
    implicitHeight: phase === 3 ? 37+32*capacity : 146
    Behavior on implicitHeight { NumberAnimation { duration: 380 } }
    clip: true
    Text {
        anchors.horizontalCenter: parent.horizontalCenter
        color: "#acbbcf"; font.bold: true; font.pixelSize: 11; font.letterSpacing: 1
        text: (card.game?.demo ? "PRÉVIA • " : "") +
              ["FIM DE JOGO","EMPATE • +1 PT","EMPATE • +1 PT","CLASSIFICAÇÃO"][card.phase]
    }
    Repeater {
        model: card.game ? [card.game.home, card.game.away] : []
        delegate: Column {
            required property int index
            required property var modelData
            width: 130; spacing: 4; y: 23
            x: (card.width-width)/2 + (index ? 1 : -1)*(card.phase === 0 ? 99 : 61)
            scale: card.phase >= 2 ? 0.66 : 1
            opacity: card.phase === 3 ? 0 : 1
            Behavior on x { NumberAnimation { duration: 620; easing.type: Easing.InOutCubic } }
            Behavior on scale { NumberAnimation { duration: 480; easing.type: Easing.InOutSine } }
            Behavior on opacity { NumberAnimation { duration: 240 } }
            Image { anchors.horizontalCenter: parent.horizontalCenter; width: 46; height: 46
                source: modelData.logo; fillMode: Image.PreserveAspectFit; mipmap: true }
            Text { width: parent.width; horizontalAlignment: Text.AlignHCenter; color: "#e0e7ef"
                font.bold: true; elide: Text.ElideRight; text: modelData.name }
        }
    }
    Column {
        anchors.horizontalCenter: parent.horizontalCenter; spacing: 3
        y: card.phase === 0 ? 42 : 89
        Behavior on y { NumberAnimation { duration: 550; easing.type: Easing.InOutCubic } }
        property real shown: card.phase < 2 ? 1 : 0
        Behavior on shown { NumberAnimation { duration: 280 } }
        opacity: shown*card.scoreReveal
        Text { anchors.horizontalCenter: parent.horizontalCenter; color: "#e2e8f0"; font.bold: true
            font.pixelSize: 24; text: card.game ? card.game.home.goals+" : "+card.game.away.goals : "" }
        Rectangle { anchors.horizontalCenter: parent.horizontalCenter; width: 100; height: 20; radius: 10
            color: "#293444"; opacity: card.phase === 1 ? 1 : 0
            Behavior on opacity { NumberAnimation { duration: 300 } }
            Text { anchors.centerIn: parent; color: "#cbd5e1"; font.pixelSize: 10; text: "+1 ponto cada" }
        }
    }
    Item {
        x: 6; y: 27; width: parent.width-12; height: card.capacity*32; clip: true
        opacity: card.phase === 3 ? 1 : 0
        Behavior on opacity { NumberAnimation { duration: 380 } }
        Repeater {
            model: card.phase === 3 ? card.rows : []
            delegate: Rectangle {
                required property int index
                required property var modelData
                readonly property bool featured: index === card.homeIndex || index === card.awayIndex
                width: parent.width; height: 29; y: index*32-card.scroll; radius: 8
                color: featured ? "#2d3949" : "#181d23"
                border.width: featured ? 1 : 0; border.color: "#64748b"
                Text { x: 8; anchors.verticalCenter: parent.verticalCenter; color: "#bbc7d7"; text: modelData.rank+"º" }
                Image { x: 38; y: 2; width: 25; height: 25; source: modelData.logo||""; fillMode: Image.PreserveAspectFit; mipmap: true }
                Text { x: 71; width: parent.width-138; anchors.verticalCenter: parent.verticalCenter; color: "#e2e8f0"
                    font.bold: parent.featured; text: modelData.name; elide: Text.ElideRight }
                Text { anchors.right: parent.right; anchors.rightMargin: 8; anchors.verticalCenter: parent.verticalCenter
                    color: "#ccd6e3"; text: modelData.points+" pts" }
            }
        }
    }
}
