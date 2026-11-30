import QtQuick
Item {
    id:view
    property var booking
    property bool demo:false
    property real slide:0
    property real turn:0
    onBookingChanged:{
        sequence.stop();slide=0;turn=0
        if(booking)sequence.start()
    }
    SequentialAnimation {
        id:sequence
        PauseAnimation {duration:780}
        NumberAnimation {target:view;property:"slide";to:1;duration:580;easing.type:Easing.InOutCubic}
        PauseAnimation {duration:850}
        NumberAnimation {target:view;property:"turn";to:1;duration:680;easing.type:Easing.InOutCubic}
    }
    readonly property bool second:booking?.kind==="second"
    readonly property bool red:booking?.kind==="red" || (second && turn>=0.5)
    Text {anchors.horizontalCenter:parent.horizontalCenter;color:view.red?"#ff8882":"#f6cf61";font.bold:true
        text:(view.demo?"PRÉVIA • ":"")+(view.red?(view.second?"SEGUNDO AMARELO • EXPULSO":"CARTÃO VERMELHO"):"CARTÃO AMARELO")+
             (view.booking?.minute?" • "+view.booking.minute:"") }
    Column {x:8+15*view.slide;y:23;width:view.width*0.54;spacing:2;opacity:view.slide
        PlayerPortrait {anchors.horizontalCenter:parent.horizontalCenter;width:64;height:53;person:view.booking}
        Text {width:parent.width;horizontalAlignment:Text.AlignHCenter;elide:Text.ElideRight;text:view.booking?.player||"";color:"white";font.bold:true}
        Text {anchors.horizontalCenter:parent.horizontalCenter;text:view.booking?.club||"";color:"#bcc4d2";font.pixelSize:11}
    }
    Rectangle {
        id:first
        x:view.width/2-width/2+view.width*0.24*view.slide;y:38;width:36;height:53;radius:5
        rotation:-5*view.slide;color:view.booking?.kind==="red"?"#ef494f":"#ffd04a"
        opacity:view.second?1-view.turn:1
    }
    Rectangle {
        visible:view.second && view.slide>0.98
        x:first.x+9*(1-view.turn);y:first.y+6*(1-view.turn);width:first.width;height:first.height;radius:5
        color:view.red?"#ef494f":"#ffdb62";border.color:"#876b37"
        transform:Rotation {origin.x:18;origin.y:26;axis.y:1;axis.z:0;angle:180*view.turn}
    }
}
