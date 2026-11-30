import QtQuick

Item {
    id: tree
    property var game
    property real progress: 0
    readonly property real boxWidth: (width-48)/2
    component ClubRow: Item {
        property string club: ""
        property string crest: ""
        property string tally: ""
        property bool leading: false
        height: 21
        Image { x: 7; y: 1; width: 19; height: 19; source: parent.crest; fillMode: Image.PreserveAspectFit; mipmap: true }
        Text { x: 31; anchors.verticalCenter: parent.verticalCenter; width: parent.width-40-score.width
            text: parent.club; elide: Text.ElideRight; font.pixelSize: 11; font.bold: parent.leading
            color: parent.leading ? "#fff4d9" : "#c0c5cc" }
        Text { id: score; anchors.right: parent.right; anchors.rightMargin: 7; anchors.verticalCenter: parent.verticalCenter
            text: parent.tally; font.bold: true; font.pixelSize: 11; color: "#e1e4e8" }
    }
    Repeater {
        model: [false,true]
        delegate: Rectangle {
            id: feeder
            required property bool modelData
            x: 4; y: modelData ? 108 : 26; width: tree.boxWidth; height: 74; radius: 11
            color: "#282b32"; border.color: "#393d45"
            Text { x: 8; y: 5; font.pixelSize: 9; color: "#afb6c2"
                text: !feeder.modelData ? (tree.game?.leg||"Jogo único").toUpperCase()+(tree.game?.home.pen!=null?" • PÊNALTIS":" • FINALIZADO") :
                      tree.game?.otherTie ? "OUTRO CONFRONTO" : "OUTRA VAGA" }
            Column { y: 23; width: parent.width
                Repeater {
                    model: !tree.game ? [] : !feeder.modelData ? [tree.game.home,tree.game.away] :
                           tree.game.otherTie || [{name:tree.game.opponent||"A definir",logo:tree.game.opponentLogo||""}]
                    delegate: ClubRow {
                        required property var modelData
                        width: parent.width; club: modelData.name; crest: modelData.logo||""
                        tally: (modelData.goals??"")+(modelData.pen!=null?" ("+modelData.pen+")":"")
                        leading: String(modelData.id)===tree.game.qualified || (!!tree.game.opponent && club===tree.game.opponent)
                    }
                }
            }
        }
    }
    Item {
        x: 4+tree.boxWidth; width: 40; height: parent.height
        Rectangle { y: 63; width: 20*tree.progress; height: 1; color: "#cdb47c" }
        Rectangle { y: 145; width: 20*tree.progress; height: 1; color: "#818995" }
        Rectangle { x: 19; y: 63; width: 1; height: 82*tree.progress; color: "#94979d" }
        Rectangle { x: 20; y: 104; width: 20*tree.progress; height: 1; color: "#cdb47c" }
    }
    Rectangle {
        x: tree.width-tree.boxWidth-4; y: 59; width: tree.boxWidth; height: 90
        radius: 11; color: "#2c2d31"; border.color: "#766442"
        Text { x: 9; y: 8; text: tree.game?.nextStage||"PRÓXIMA FASE"; color: "#f3c56d"; font.bold: true; font.pixelSize: 10 }
        ClubRow { y: 59; width: parent.width; club: tree.game?.opponent||"A definir"; crest: tree.game?.opponentLogo||"" }
    }
}
