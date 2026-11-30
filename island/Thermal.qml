import QtQuick
Item {
    id:card
    property bool demo:false
    property string chip:""
    property var sample
    property real travel:0
    property real fill:0
    onChipChanged:{movement.stop();travel=0;fill=0;if(chip)movement.start()}
    SequentialAnimation {
        id:movement
        PauseAnimation {duration:650}
        NumberAnimation {target:card;property:"travel";to:1;duration:540;easing.type:Easing.InOutCubic}
        NumberAnimation {target:card;property:"fill";to:1;duration:760;easing.type:Easing.OutCubic}
    }
    Canvas {
        width:120;height:64;x:card.width/4-width/2;y:23
        visible:card.fill>0 && card.sample?.temp!=null
        property real fraction:card.fill*Math.max(0,Math.min(1,(card.sample?.temp||0)/(card.chip==="GPU"?105:100)))
        onFractionChanged:requestPaint()
        onVisibleChanged:if(visible)requestPaint()
        onPaint:{
            const ctx=getContext("2d");ctx.reset()
            ctx.lineCap="round";ctx.lineWidth=7;ctx.strokeStyle="#b8aa9c"
            ctx.beginPath();ctx.arc(60,60,55,Math.PI,2*Math.PI);ctx.stroke()
            ctx.lineWidth=4
            ctx.strokeStyle="#39404a"
            ctx.beginPath();ctx.arc(60,60,55,Math.PI,2*Math.PI);ctx.stroke()
            ctx.strokeStyle="#ffab70"
            ctx.beginPath();ctx.arc(60,60,55,Math.PI,Math.PI*(1+fraction));ctx.stroke()
        }
    }
    Text {anchors.horizontalCenter:parent.horizontalCenter;color:"#ffb779";font.bold:true
        text:(card.demo?"PRÉVIA • ":"")+card.chip+" • TEMPERATURA ALTA"}
    Repeater {
        model:[false,true]
        delegate:Column {
            required property bool modelData
            width:card.width/2
            x:card.width/4+(modelData?1:-1)*card.width/4*card.travel
            y:43;spacing:4;opacity:modelData?1:card.travel
            Text {anchors.horizontalCenter:parent.horizontalCenter;font.bold:true;font.pixelSize:30
                color:modelData?"white":"#ffac74"
                text:modelData?(card.sample?.usage!=null?Math.round(card.sample.usage)+"%":"—"):
                    (card.sample?.temp!=null?Math.round(card.sample.temp)+" °C":"—")}
            Text {anchors.horizontalCenter:parent.horizontalCenter;color:"#c0c5ce"
                text:modelData?"Uso da "+card.chip:"Temperatura"}
        }
    }
}
