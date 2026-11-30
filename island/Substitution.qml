import QtQuick
Item {
    id:view
    property var person
    property bool demo:false
    property real reveal:0
    property real slide:0
    property real arrow:0
    readonly property bool incoming:person?.incoming===true
    onPersonChanged:{
        sequence.stop();reveal=0;slide=0;arrow=0
        if(person)sequence.start()
    }
    SequentialAnimation {
        id:sequence
        PauseAnimation {duration:800}
        NumberAnimation {target:view;property:"reveal";to:1;duration:480;easing.type:Easing.InOutSine}
        PauseAnimation {duration:600}
        NumberAnimation {target:view;property:"slide";to:1;duration:550;easing.type:Easing.InOutCubic}
        NumberAnimation {target:view;property:"arrow";to:1;duration:380;easing.type:Easing.OutCubic}
    }
    Text {anchors.horizontalCenter:parent.horizontalCenter;color:"#c5ccdb";font.bold:true
        text:(view.demo?"PRÉVIA • ":"")+"SUBSTITUIÇÃO"+(view.person?.minute?" • "+view.person.minute:"")}
    Text {anchors.centerIn:parent;text:"★";font.pixelSize:50;color:"#f3c56d";opacity:1-view.reveal;scale:1+0.2*view.reveal}
    Column {width:view.width*0.56;x:(view.width-width)/2-view.slide*view.width*0.21;y:24;spacing:3;opacity:view.reveal
        PlayerPortrait {anchors.horizontalCenter:parent.horizontalCenter;width:70;height:59;person:view.person}
        Text {width:parent.width;horizontalAlignment:Text.AlignHCenter;elide:Text.ElideRight
            color:"white";font.bold:true;text:view.person?.player||""}
    }
    Column {x:view.width*0.65;y:30+16*(1-view.arrow);opacity:view.arrow
        Text {anchors.horizontalCenter:parent.horizontalCenter;font.pixelSize:39;font.bold:true
            color:view.incoming?"#65e69e":"#ff787c";text:view.incoming?"↑":"↓"}
        Text {anchors.horizontalCenter:parent.horizontalCenter;color:"white";font.bold:true;text:view.incoming?"ENTROU":"SAIU"}
    }
}
