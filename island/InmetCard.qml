import QtQuick
import QtQuick.Controls
import QtQuick.Layouts
ColumnLayout {
    id:card
    property string message:""
    property bool expanded:false
    readonly property var lines:message.replace(/^INMET • /,"").split("\n")
    spacing:5
    Text {text:"INMET • CAMPINAS";font.pixelSize:11;font.bold:true;color:"#ffa99d"}
    Text {text:card.lines[0]||"";color:"white";font.bold:true;font.pixelSize:17
        Layout.fillWidth:true;wrapMode:Text.Wrap;textFormat:Text.PlainText}
    Text {text:card.lines[1]||"";color:"#c2c7ce";font.pixelSize:11}
    Text {visible:!card.expanded;text:card.lines[2]||"";color:"#e0e2e8";font.pixelSize:14
        Layout.fillWidth:true;wrapMode:Text.Wrap;maximumLineCount:3;elide:Text.ElideRight;textFormat:Text.PlainText}
    Flickable {
        id:scroller;visible:card.expanded;clip:true;Layout.fillWidth:true
        Layout.preferredHeight:Math.min(full.implicitHeight,185)
        contentWidth:width;contentHeight:full.implicitHeight;boundsBehavior:Flickable.StopAtBounds
        ScrollBar.vertical:ScrollBar{}
        Text {id:full;width:scroller.width-12;text:card.lines.slice(2).join("\n\n")
            wrapMode:Text.Wrap;textFormat:Text.PlainText;color:"#e4e6eb";font.pixelSize:14}
    }
    RowLayout {
        Button {text:card.expanded?"Recolher":"Ver boletim completo"
            onClicked:{card.expanded=!card.expanded;scroller.contentY=0}}
        Text {text:"via RadarMeteorológico";font.pixelSize:10;color:"#adb4c2"}
    }
}
