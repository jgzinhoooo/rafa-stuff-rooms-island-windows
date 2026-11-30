import QtQuick
Item {
    id:card
    property var review
    property real cross:0
    property real swap:0
    function ink(kind){return kind==="yellow"?"#ffd057":"#ff585e"}
    onReviewChanged:{sequence.stop();cross=0;swap=0;if(review)sequence.start()}
    SequentialAnimation {
        id:sequence
        PauseAnimation {duration:750}
        NumberAnimation {target:card;property:"cross";to:1;duration:300}
        PauseAnimation {duration:380}
        NumberAnimation {target:card;property:"swap";to:1;duration:570;easing.type:Easing.InOutCubic}
    }
    Text {anchors.horizontalCenter:parent.horizontalCenter;color:"#ffc785";font.bold:true
        text:(card.review?.demo?"PRÉVIA • ":"")+"VAR • CARTÃO REVISTO "+(card.review?.minute||"")}
    Rectangle {
        width:34;height:48;radius:5;y:31
        x:(parent.width-width)/2-(card.review?.applied?44*card.swap:0)
        color:card.ink(card.review?.original);rotation:-5
        opacity:1-0.35*card.swap
        Text {anchors.centerIn:parent;text:"×";font.bold:true;font.pixelSize:45;color:"#241b20";opacity:card.cross}
    }
    Rectangle {
        visible:!!card.review?.applied;width:34;height:48;radius:5
        y:31+10*(1-card.swap);x:(parent.width-width)/2+44*card.swap
        opacity:card.swap;color:card.ink(card.review?.applied)
    }
    Text {anchors.horizontalCenter:parent.horizontalCenter;y:87;color:"white";font.bold:true
        text:card.review?.applied==="red"?"Amarelo → vermelho":card.review?.applied==="yellow"?"Vermelho → amarelo":"Cartão anulado"}
    Text {anchors.horizontalCenter:parent.horizontalCenter;y:106;color:"#c6cbd4";text:card.review?.player||"";textFormat:Text.PlainText}
}
