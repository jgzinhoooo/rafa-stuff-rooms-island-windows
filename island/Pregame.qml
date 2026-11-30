import QtQuick
Item {
    id:card
    property var game
    property double now:Date.now()
    property real spread:0
    readonly property int seconds:game?Math.max(0,Math.ceil((Date.parse(game.date)-now)/1000)):0
    function two(n){return String(n).padStart(2,"0")}
    onVisibleChanged:{
        motion.stop();spread=0
        if(visible){now=Date.now();motion.start()}
    }
    NumberAnimation {id:motion;target:card;property:"spread";from:0;to:1;duration:740;easing.type:Easing.InOutCubic}
    Timer {interval:250;running:card.visible;repeat:true;onTriggered:card.now=Date.now()}
    Text {anchors.horizontalCenter:parent.horizontalCenter;color:"#edc976";font.pixelSize:11;font.bold:true
        text:"FINAL • "+(card.game?.cup||"").toUpperCase()}
    Column {
        y:32;anchors.horizontalCenter:parent.horizontalCenter;spacing:6
        Text {anchors.horizontalCenter:parent.horizontalCenter;color:"white";font.pixelSize:19;font.bold:true
            text:card.seconds?(card.seconds>=3600?Math.floor(card.seconds/3600)+":":"")+card.two(Math.floor(card.seconds/60)%60)+":"+card.two(card.seconds%60):"Atraso"}
        VectorIcon {anchors.horizontalCenter:parent.horizontalCenter;width:36;height:36;name:"trophy"}
    }
    Repeater {
        model:card.game?[card.game.home,card.game.away]:[]
        delegate:Column {
            required property int index
            required property var modelData
            width:104;y:31;spacing:6;opacity:card.spread
            x:(card.width-width)/2+(index?1:-1)*(card.width/2-width/2-6)*card.spread
            Image {anchors.horizontalCenter:parent.horizontalCenter;width:44;height:44;source:modelData.logo;fillMode:Image.PreserveAspectFit;mipmap:true}
            Text {width:parent.width;text:modelData.name;color:"white";font.bold:true;font.pixelSize:13
                horizontalAlignment:Text.AlignHCenter;elide:Text.ElideRight}
        }
    }
}
