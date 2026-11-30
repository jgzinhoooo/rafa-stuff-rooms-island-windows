import QtQuick
Item {
    id:card
    property var game
    readonly property var goal: game?.goal
    property bool portrait:false
    property string tally:""
    function reset(){
        switchView.stop()
        portrait=false
        tally=""
        if(!goal?.player)return
        switchView.start()
        const slug=({"775":"uefa.champions","783":"conmebol.libertadores","15":"esp.1","85":"bra.1"})[game.leagueId]
        if(!goal.athlete || !slug || !game.year || goal.own)return
        const original=goal
        const req=new XMLHttpRequest()
        req.open("GET","https://sports.core.api.espn.com/v2/sports/soccer/leagues/"+slug+"/seasons/"+game.year+"/types/1/athletes/"+goal.athlete+"/statistics")
        req.onreadystatechange=function(){
            if(req.readyState!==4 || req.status!==200 || card.goal!==original)return
            try {
                for(const c of JSON.parse(req.responseText).splits.categories){
                    const goals=c.stats.find(s=>s.name==="totalGoals")
                    if(goals && goals.value>0){card.tally=goals.value+(goals.value===1?" gol":" gols")+" na competição";break}
                }
            }catch(error){}
        }
        req.send()
    }
    onGoalChanged:reset()
    Timer { id:switchView; interval:2550; onTriggered:card.portrait=true }
    Text { anchors.horizontalCenter:parent.horizontalCenter; color:"#f3c56d"; font.bold:true
        text:(card.game?.demo?"PRÉVIA • ":"")+"GOL"+(card.goal?.minute?" • "+card.goal.minute:"")+
             (card.goal?.penalty?" • PÊNALTI":card.goal?.own?" • CONTRA":"") }
    Column {
        anchors.horizontalCenter:parent.horizontalCenter;y:33;spacing:6
        opacity:card.portrait?0:1; Behavior on opacity { NumberAnimation {duration:230} }
        Text {anchors.horizontalCenter:parent.horizontalCenter;text:"⚽";font.pixelSize:36}
        Text {anchors.horizontalCenter:parent.horizontalCenter;text:card.goal?.club||"";color:"white";font.pixelSize:19;font.bold:true}
    }
    Repeater {
        model:card.goal&&!card.portrait?26:0
        delegate:Rectangle {
            required property int index
            property real t:0
            readonly property real angle:Math.random()*6.283
            readonly property real reach:35+Math.random()*64
            width:3;height:6;radius:1;color:["#f3c56d","#92dacf","#e7e9fc"][index%3]
            x:card.width/2+Math.cos(angle)*reach*t
            y:52+Math.sin(angle)*reach*t+38*t*t
            rotation:t*245;opacity:1-t
            SequentialAnimation on t {loops:2;PauseAnimation{duration:index*18}
                NumberAnimation{from:0;to:1;duration:865;easing.type:Easing.OutQuad}}
        }
    }
    Column {
        anchors.horizontalCenter:parent.horizontalCenter;y:card.portrait?22:44;spacing:3
        opacity:card.portrait?1:0;Behavior on y{NumberAnimation{duration:420;easing.type:Easing.OutCubic}}
        Behavior on opacity{NumberAnimation{duration:350}}
        PlayerPortrait {anchors.horizontalCenter:parent.horizontalCenter;width:76;height:62;person:card.goal}
        Text {anchors.horizontalCenter:parent.horizontalCenter;text:card.goal?.player||"";font.pixelSize:18;font.bold:true;color:"white"}
        Text {anchors.horizontalCenter:parent.horizontalCenter;text:card.tally;color:"#c3cdda";font.pixelSize:12}
    }
}
