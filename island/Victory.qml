import QtQuick
import "Scores.js" as Scores
Item {
 id:card
 property color gold: "#f3c56d"
 property bool resetting:false
 property real scoreReveal:1
 property var game:null
 property var rows:[]
 property int phase:0
 readonly property var winner: !game?null:game.qualified?(String(game.home.id)===String(game.qualified)?game.home:game.away):Number(game.home.goals)>Number(game.away.goals)?game.home:game.away
 readonly property bool homeWon: !!game && winner?.id===game.home.id
 readonly property bool bracket: !!game?.qualified && phase===4
 readonly property bool trophy: bracket && game.stage==="FINAL"
 property real advance: bracket ? 1 : 0
 Behavior on advance { enabled:!card.resetting; NumberAnimation { duration:1100; easing.type:Easing.InOutCubic } }
 readonly property bool table: phase===4 && rows.length>0
 readonly property int slot: Math.max(0,rows.findIndex(v=>String(v.id)===String(winner?.id)))
 readonly property int visibleRows: Math.min(4,rows.length)
 readonly property int scrollRows: Math.max(0,Math.min(slot-1,rows.length-visibleRows))
 property real highlightStrength: 0
 property real scrollOffset: 0
 onTableChanged: {
  descent.stop()
  highlightStrength=0
  scrollOffset=0
  if(table && scrollRows>0) descent.start()
 }
 SequentialAnimation {
  id:descent
  PauseAnimation { duration:1100 }
  NumberAnimation { target:card; property:"scrollOffset"; to:card.scrollRows*31
   duration:Math.min(3200,850+card.scrollRows*145); easing.type:Easing.InOutCubic }
  NumberAnimation { target:card; property:"highlightStrength"; to:0.38; duration:180; easing.type:Easing.OutSine }
  NumberAnimation { target:card; property:"highlightStrength"; to:0.23; duration:360; easing.type:Easing.InOutSine }
 }
 property real centerTravel: phase>0 ? 1 : 0
 property real dockTravel: table ? 1 : 0
 Behavior on centerTravel { enabled:!card.resetting; NumberAnimation { duration:780; easing.type:Easing.InOutSine } }
 Behavior on dockTravel { enabled:!card.resetting; NumberAnimation { duration:1000; easing.type:Easing.InOutCubic } }
 function mix(a,b,t){return a+(b-a)*t}
 implicitHeight:mix(mix(132,card.trophy?170:192,advance),68+visibleRows*31,dockTravel)
 clip:true
 Text {anchors.top:parent.top;anchors.horizontalCenter:parent.horizontalCenter;text:(card.game?.demo?"PRÉVIA   ·   ":"")+(card.game?.stage ? card.game.stage+" • "+(card.phase===0?"FIM DE JOGO":card.bracket?(card.trophy?"CAMPEÃO":"CHAVEAMENTO"):"CLASSIFICAÇÃO") : card.table?"CLASSIFICAÇÃO":card.phase===0?"FIM DE JOGO":"VITÓRIA");color:card.gold;font.pixelSize:11;font.bold:true;font.letterSpacing:1}
 Item {
  // Reveal the standings once the moving crest has cleared the middle rows.
  opacity:Math.max(0,Math.min(1,(card.dockTravel-0.72)/0.28))
  x:0; y:30; width:parent.width; height:card.visibleRows*31; clip:true
 Repeater{model:card.table?card.rows:[]
  delegate:Item{required property int index;required property var modelData;property real arrival: Math.max(0,Math.min(1,(card.dockTravel-Math.min(index*0.06,0.4))/(1-Math.min(index*0.06,0.4))))
   opacity:arrival;x:6;y:index*31-card.scrollOffset+8*(1-arrival);width:card.width-12;height:29
   Rectangle{anchors.fill:parent;radius:8;color:index===card.slot?Qt.tint("#181e20",Qt.rgba(card.gold.r,card.gold.g,card.gold.b,card.scrollRows>0?card.highlightStrength:0.23)):"#181e20"}
   Text{x:8;anchors.verticalCenter:parent.verticalCenter;text:modelData.rank+"º";color:"#bed4c7"}
   Image {
    x:36; anchors.verticalCenter:parent.verticalCenter
    visible:index!==card.slot || card.scrollRows>0
    width:25; height:25; source:modelData.logo||""
    fillMode:Image.PreserveAspectFit; smooth:true; mipmap:true
   }
   Text{x:68;anchors.verticalCenter:parent.verticalCenter;visible:index!==card.slot || card.scrollRows>0;text:modelData.name;color:"white"}
   Text{anchors.right:parent.right;anchors.rightMargin:8;anchors.verticalCenter:parent.verticalCenter;text:modelData.points+" pts";color:"white"}
  }
 }
 }
 Rectangle {
  visible:card.table; opacity:card.dockTravel
  anchors.horizontalCenter:parent.horizontalCenter; y:36+card.visibleRows*31
  width:lossLabel.implicitWidth+16; height:20; radius:10; color:"#402125"
  Text { id:lossLabel; anchors.centerIn:parent; font.pixelSize:10; color:"#ffacb0"
   text:"Derrota · "+((card.homeWon?card.game?.away:card.game?.home)?.name||"") }
 }
 Item {
  anchors.fill:parent; visible:card.bracket; opacity:card.advance
  Bracket { anchors.fill:parent; visible:card.bracket&&!card.trophy
   game:visible?card.game:null; progress:card.advance }
  VectorIcon {
   visible:card.trophy; anchors.horizontalCenter:parent.horizontalCenter
   y:20+24*(1-card.advance); width:46;height:46;name:"trophy"
  }
  Rectangle {
   visible:card.trophy; anchors.horizontalCenter:parent.horizontalCenter;y:133
   width:Math.min(parent.width-16,banner.implicitWidth+24);height:24;radius:12;color:"#49391e"
   Text { id:banner; anchors.centerIn:parent; color:card.gold;font.bold:true;font.pixelSize:11
    text:"CAMPEÃO"+(card.game?.cup?" • "+card.game.cup.toUpperCase():"") }
  }
 }
 Item{
  opacity:card.table && card.scrollRows>0 ? Math.max(0,1-card.dockTravel/0.72) : 1
  width:card.width;height:parent.height
  readonly property real centerX:card.mix(card.homeWon?75:width-75,width/2,card.centerTravel)
  Image {
   id:crest; source:card.winner?.logo||"";width:card.mix(card.mix(50,card.trophy?36:22,card.advance),25,card.dockTravel);height:width
   x:card.mix(card.mix(parent.centerX-25,card.trophy?(parent.width-width)/2:parent.width/2+29,card.advance),42,card.dockTravel)
   y:card.mix(card.mix(27,card.trophy?71:89,card.advance),32+Math.min(card.slot,card.visibleRows-1)*31,card.dockTravel)
   fillMode:Image.PreserveAspectFit;mipmap:true
  }
  Text {
   width:Math.min(card.bracket&&!card.trophy?card.width/2-70:145,implicitWidth);text:card.winner?.name||"";color:"white";font.bold:true;elide:Text.ElideRight
   x:card.mix(card.mix(parent.centerX-width/2,card.trophy?(parent.width-width)/2:parent.width/2+56,card.advance),74,card.dockTravel)
   y:card.mix(card.mix(73,card.trophy?110:91,card.advance),34+Math.min(card.slot,card.visibleRows-1)*31,card.dockTravel)
  }
 }
 Column{x:card.homeWon?card.width-width-10:10;y:27;width:130;opacity:card.phase===0?1:0;Behavior on opacity{ enabled:!card.resetting;NumberAnimation{duration:350}}
  Image{anchors.horizontalCenter:parent.horizontalCenter;width:50;height:50;mipmap:true;source:card.game?(card.homeWon?card.game.away.logo:card.game.home.logo):"";fillMode:Image.PreserveAspectFit}
  Text{anchors.horizontalCenter:parent.horizontalCenter;text:card.game?(card.homeWon?card.game.away.name:card.game.home.name):"";color:"white"}
 }
 Text{anchors.horizontalCenter:parent.horizontalCenter;y:card.phase===0?44:91;Behavior on y{ enabled:!card.resetting;NumberAnimation{duration:480}}text:Scores.score(card.game);font.bold:true;font.pixelSize:27;color:"white";property real phaseOpacity:card.phase<3?1:0;Behavior on phaseOpacity{ enabled:!card.resetting;NumberAnimation{duration:360}}opacity:phaseOpacity*card.scoreReveal}
 Item{anchors.fill:parent;z:card.trophy?-1:0;opacity:card.phase===2 || card.trophy?1:0;Behavior on opacity{ enabled:!card.resetting;NumberAnimation{duration:280}}
  Repeater {
   model: parent.opacity>0 ? 48 : 0
   delegate: Rectangle {
    id:piece
    property real progress:0
    property real startX:0
    property real startY:0
    property real drift:0
    property real lift:0
    property real spin:0
    property int delay:0
    property int flight:1400
    function launch(){
     const edge=Math.floor(Math.random()*3)
     startX=edge===0?0.02+Math.random()*0.13:edge===1?0.85+Math.random()*0.13:Math.random()
     startY=edge===2?-0.06:0.32+Math.random()*0.57
     drift=edge===2?(Math.random()-0.5)*0.42:(edge===0?1:-1)*(0.15+Math.random()*0.5)
     lift=edge===2?0.12:0.55+Math.random()*0.8
     spin=(Math.random()<0.5?-1:1)*(180+Math.random()*480)
     delay=Math.floor(Math.random()*620)
     flight=1150+Math.floor(Math.random()*650)
     progress=0
     burst.restart()
    }
    width:3+Math.random()*3;height:4+Math.random()*5;radius:1
    color:["#ffbd55","#71edba","#bd94ff","#66baff","#ff819e"][Math.floor(Math.random()*5)]
    x:card.width*(startX+drift*progress)
    y:card.height*(startY-lift*progress+(1.15-startY+lift)*progress*progress)
    rotation:spin*progress
    opacity:Math.min(1,progress*18,(1-progress)*9)
    Component.onCompleted:launch()
    SequentialAnimation {
     id:burst
     PauseAnimation{duration:piece.delay}
     NumberAnimation{target:piece;property:"progress";from:0;to:1;duration:piece.flight}
     onFinished:if(card.phase===2)piece.launch()
    }
   }
  }
 }
}
