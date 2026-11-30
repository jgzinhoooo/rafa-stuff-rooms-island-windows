import QtQuick

Item {
    id: card
    property var review
    readonly property string reason: review?.reason || ""
    property real dissolve: 0
    property real play: 0
    property real pulse: 0
    onReviewChanged: {
        replay.stop(); dissolve=0; play=0; pulse=0
        if (review) replay.start()
    }
    SequentialAnimation {
        id: replay
        PauseAnimation { duration: 920 }
        NumberAnimation { target:card; property:"dissolve"; to:1; duration:420; easing.type:Easing.InOutSine }
        NumberAnimation { target:card; property:"play"; to:1; duration:1250; easing.type:Easing.InOutSine }
        PauseAnimation { duration:160 }
        NumberAnimation { target:card; property:"pulse"; to:1; duration:820; easing.type:Easing.OutCubic }
    }
    Text {
        anchors.horizontalCenter:parent.horizontalCenter
        text:(card.review?.demo?"PRÉVIA   ·   ":"")+"VAR   ·   GOL ANULADO"+(card.review?.minute?"   "+card.review.minute:"")
        font.pixelSize:11; font.bold:true; font.letterSpacing:0.7; color:"#ffc58d"
    }
    Rectangle {
        anchors.horizontalCenter:parent.horizontalCenter; y:21; width:Math.min(238,parent.width-12); height:76
        radius:12; clip:true; border.width:1; border.color:"#37444a"
        gradient:Gradient { GradientStop{position:0;color:"#1d3235"} GradientStop{position:1;color:"#101c22"} }
        Canvas {
            id:film; anchors.centerIn:parent; width:210;height:74
            Connections {target:card; function onPlayChanged(){film.requestPaint()}
                function onPulseChanged(){film.requestPaint()} function onDissolveChanged(){film.requestPaint()}
                function onReviewChanged(){film.requestPaint()} }
            onPaint:{
                const c=getContext("2d"); c.reset(); c.lineJoin="round";c.lineCap="round"
                const t=card.play, d=card.dissolve
                const ivory="#f1f3ef", blue="#83c4ed", coral="#ff9983", amber="#ffd085"
                function line(points,color,w){
                    c.beginPath();c.moveTo(points[0],points[1])
                    for(let i=2;i<points.length;i+=2)c.lineTo(points[i],points[i+1])
                    c.strokeStyle=color;c.lineWidth=w;c.stroke()
                }
                function disc(x,y,r,color){c.beginPath();c.arc(x,y,r,0,Math.PI*2);c.fillStyle=color;c.fill()}
                function ring(x,y,r,color,w){c.beginPath();c.arc(x,y,r,0,Math.PI*2);c.strokeStyle=color;c.lineWidth=w;c.stroke()}
                function ball(x,y){
                    disc(x,y,6.4,ivory);disc(x,y,2.2,"#354553")
                    for(let i=0;i<3;i++){const a=i*2.094+t*2;disc(x+4.8*Math.cos(a),y+4.8*Math.sin(a),1.1,"#354553")}
                }
                function marker(x,y){
                    if(card.pulse<=0)return
                    c.save();c.globalAlpha*=1-card.pulse;ring(x,y,7+15*card.pulse,amber,2);c.restore()
                }
                function runner(x,y,color,stride){
                    disc(x+3,y-17,4.2,ivory)
                    line([x+1,y-10,x-3,y],color,6)
                    line([x,y-8,x+6,y-4,x+10,y-7],color,2.8)
                    line([x-3,y,x+4,y+5,x+6+stride,y+12],color,3.6)
                    line([x-3,y,x-10,y+5,x-14-stride,y+4],color,3.6)
                }
                c.globalAlpha=1-d
                if(d<1){
                    disc(105,35,30,"#233740")
                    line([82,65,87,54,98,48,112,48,124,54,130,65],"#99afbd",8)
                    disc(105,31,12,"#dde4e5")
                    c.beginPath();c.arc(105,31,18,Math.PI,2*Math.PI);c.strokeStyle=blue;c.lineWidth=3;c.stroke()
                    line([87,29,87,37],blue,5);line([123,29,123,37],blue,5)
                    line([123,37,119,43,110,43],blue,2);disc(110,43,2.4,amber)
                }
                c.globalAlpha=d
                if(!d)return
                line([8,62,202,62],"#48605e",1)
                if(card.reason==="Impedimento"){
                    const x=96+34*t
                    for(let y=5;y<65;y+=8)line([112,y,112,y+4],amber,1.6)
                    runner(109,43,blue,0);runner(x,29,coral,2*t)
                    line([27,51,37,50],"#728786",1.4);ball(48+30*t,48-6*t)
                    if(t>0.85)line([113,9,x,9],coral,2)
                    marker(x,13)
                }else if(card.reason==="Falta"){
                    line([37,14,62+12*t,40,75+15*t,53],blue,8)
                    line([75+15*t,53,85+15*t,53],"#cbe8fa",6)
                    line([124,12,113,35,102-3*t,52],coral,8)
                    line([102-3*t,52,111,56],"#ffd2c6",6)
                    ball(143+11*t,55);marker(99,52)
                }else if(card.reason==="Toque de mão"){
                    line([160,64,139,50,120,31],"#adc5dc",12)
                    line([121,32,114,25],"#e6bd9d",10)
                    for(let i=0;i<4;i++)line([111+i*3,25,106+i*3,14-Math.sin(i)*3],"#f2ceaf",2.7)
                    line([113,29,103,24],"#f2ceaf",3)
                    const x=41+63*t,y=48-22*t
                    line([x-19,y+6,x-10,y+3],"#779495",1.8);ball(x,y);marker(109,24)
                }else{
                    // Overhead view: the net lies behind the goal line, the pitch below it.
                    c.fillStyle="#142226";c.fillRect(0,0,210,17)
                    for(let x=76;x<=134;x+=6)line([x,5,x,17],"#637a77",0.8)
                    for(let y=5;y<=17;y+=4)line([75,y,135,y],"#637a77",0.8)
                    line([75,17,75,5,135,5,135,17],"#9baea9",1.4)
                    c.fillStyle="#203b35";c.fillRect(0,18,210,56)
                    line([0,18,210,18],ivory,1.8)
                    line([42,18,42,49,168,49,168,18],"#94aea3",1.2)
                    disc(75,18,2.8,ivory);disc(135,18,2.8,ivory)
                    const x=94+13*t,y=63-42*t
                    line([x-3,y+11,x-1,y+6],"#799b87",1.5)
                    ball(x,y);marker(x,y)
                }
            }
        }
    }
    Text {
        anchors.horizontalCenter:parent.horizontalCenter;y:104
        text:card.reason||"Decisão confirmada";font.bold:true;font.pixelSize:14;color:"#e2e8ec"
    }
}
