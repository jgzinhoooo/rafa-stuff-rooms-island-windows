import QtQuick
import QtQuick.Controls
import QtQuick.Layouts
import org.kde.notificationmanager as NM

ColumnLayout {
    id:ring
    property var call:null
    property int lastId:0
    signal openDiscord()
    spacing:8
    function clear(){timeout.stop();call=null}
    function refresh(){
        if(!enabled){clear();return}
        for(let i=0;i<watcher.rowCount();i++){
            const idx=watcher.index(i,0)
            const read=role=>watcher.data(idx,role)
            const app=String(read(NM.Notifications.DesktopEntryRole)||read(NM.Notifications.ApplicationNameRole)||"")
            if(!/^(com\.discordapp\.discord|discord)(\.desktop)?$/i.test(app))continue
            const title=String(read(NM.Notifications.SummaryRole)||"").replace(/<[^>]*>/g,"").trim()
            const body=String(read(NM.Notifications.BodyRole)||"").replace(/<[^>]*>/g,"").trim()
            const keys=read(NM.Notifications.ActionNamesRole)||[], labels=read(NM.Notifications.ActionLabelsRole)||[]
            const action=regex=>keys.find((key,n)=>regex.test(String(key))||regex.test(String(labels[n])))
            const accept=action(/^(accept|answer|atender|aceitar)( (call|chamada|ligação))?$/i)
            const decline=action(/^(decline|reject|recusar|rejeitar)( (call|chamada|ligação))?$/i)
            const pattern=/^(?:incoming (?:voice |video )?call|(?:recebendo |nova )?(?:chamada|ligação) (?:recebida|de )|.+ (?:is calling you|está (?:te |lhe )?ligando|está chamando você))/i
            if(!accept&&!decline&&!pattern.test(title)&&!pattern.test(body))continue
            const id=Number(read(NM.Notifications.IdRole))
            if(!id || read(NM.Notifications.ExpiredRole) || read(NM.Notifications.DismissedRole))continue
            if(call && call.id===id)return
            if(lastId===id)continue
            lastId=id
            call={id,title,body,accept,decline}
            timeout.restart()
            console.info("Ilha: chamada recebida via KDE")
            return
        }
        clear()
    }
    Timer{id:timeout;interval:45000;onTriggered:ring.clear()}
    NM.WatchedNotificationsModel {
        id:watcher
        onRowsInserted:Qt.callLater(ring.refresh)
        onRowsRemoved:Qt.callLater(ring.refresh)
        onDataChanged:Qt.callLater(ring.refresh)
        onModelReset:Qt.callLater(ring.refresh)
    }
    Text {text:"DISCORD • CHAMADA RECEBIDA";color:"#a9acff";font.bold:true;font.pixelSize:11}
    Text {Layout.fillWidth:true;text:ring.call?.title||"";textFormat:Text.PlainText;color:"white";font.pixelSize:18;font.bold:true;elide:Text.ElideRight}
    Text {Layout.fillWidth:true;text:ring.call?.body||"";visible:!!text;textFormat:Text.PlainText;color:"#cad0df";maximumLineCount:2;wrapMode:Text.Wrap;elide:Text.ElideRight}
    RowLayout {
        Button {visible:!!ring.call?.accept;text:"Atender";onClicked:{watcher.invokeAction(ring.call.id,ring.call.accept);ring.clear()}}
        Button {visible:!!ring.call?.decline;text:"Recusar";onClicked:{watcher.invokeAction(ring.call.id,ring.call.decline);ring.clear()}}
        Button {text:"Abrir Discord";onClicked:ring.openDiscord()}
    }
}
