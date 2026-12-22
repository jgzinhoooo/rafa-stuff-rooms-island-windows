import QtQuick
import QtCore as Core
import QtQuick.Controls
import QtQuick.Effects
import QtQuick.Layouts
import org.kde.kirigami as K
import "Scores.js" as Scores
import "LauncherIntel.js" as Intel
import "PhoneFootball.js" as PhoneFootball
Item {
 id:r
 property var s: ({media:{}})
  property int utilityPage: 0
  property var utilityState: ({})
  property var utilityWeatherState: ({})
  readonly property bool utilityActive: utilityPage > 0 && !launcherMode && !musicIntro &&
      !updatingActive && !ringing && !stormMessage && !spotlight
  readonly property var privacyApps: utilityState.privacy || ({})
 property var phoneMatchDetails: ({})
 property real phoneIdleSeconds:-1
 readonly property string phoneSnapshot: JSON.stringify({
    protocol: 1, version: islandVersion,
    idleSeconds: phoneIdleSeconds < 0 ? null : phoneIdleSeconds,
    matches: matches.map(game => PhoneFootball.snapshot(game, phoneMatchDetails[game.id], Scores.clockLabel(game, footballNow))),
    event: PhoneFootball.snapshot(spotlight, phoneMatchDetails[spotlight?.id], Scores.clockLabel(spotlight, footballNow)),
    music: {title: s.media.title, artist: s.media.artist, playing: s.media.playing,
            position: playhead, length: liveMedia ? null : s.media.length,
            service: s.media.service, album: s.media.album, track: s.media.track,
            art: s.media.phoneArt, repeat: s.media.loop, controls: s.media.phoneControls},
    devices: s.devices, gaming: s.gaming, alert: stormMessage
 })
 property var appLaunchers: [
    {name:"Discord",command:"",arguments:"",icon:""},
    {name:"YouTube Music",command:"",arguments:"",icon:""},
    {name:"Steam",command:"",arguments:"",icon:""},
    {name:"Arquivos",command:"",arguments:"",icon:""}
 ]
 property var allApps: []
 property var launcherFiles: []
 Connections {
    target:islandBridge
    function onAppsChanged(items) {
        r.allApps = items || []
        if(items && items.length) r.appLaunchers=items.slice(0,4)
    }
    function onFilesFound(items) {
        r.launcherFiles = items || []
    }
    function onLauncherTriggered(ch) {
        r.openLauncher(ch || "")
    }
 }
 property real playhead:0
 // Chromium can expose an indefinite duration as INT64_MAX microseconds.
 readonly property bool liveMedia:media && (!(s.media.length>0) || !Number.isSafeInteger(Math.round(s.media.length*1000000)) ||
    (s.media.position>=0 && s.media.position>s.media.length+2))
 function stamp(value){let sec=Math.max(0,Math.floor(value||0));return Math.floor(sec/60)+":"+String(sec%60).padStart(2,"0")}
  function playerName(service) {
    const id=String(service||"")
    const lower=id.toLowerCase()
    if(lower.includes("spotify"))return "Spotify"
    if(lower.includes("firefox"))return "Firefox"
    if(lower.includes("msedge"))return "Edge"
    if(lower.includes("chrome"))return "Chrome"
    if(lower.includes("youtube"))return "YouTube"
    if(lower.includes("vlc"))return "VLC"
    return id.split(/[\\/]/).pop().split("!")[0].replace(/\.exe$/i,"").slice(0,32)
  }
 Timer{interval:250;running:r.media&&!r.liveMedia&&r.s.media.playing===true&&r.s.media.position>=0;repeat:true;onTriggered:r.playhead=Math.min(r.s.media.length,r.playhead+0.25)}
 property bool ready:false
 property bool open:false
 property bool manualTools:false
 readonly property bool playerView: media && !manualTools
 readonly property bool inmet:stormMessage.startsWith("INMET • ")
 property bool discordCallAlerts:false
 readonly property bool ringing:discordCallAlerts && !!incoming.call && !stormMessage
 property string stormMessage:""
 property string availableUpdate:""
 property bool updatingActive:false
 property bool gamingPreview:false
 property bool gamingShowFps:false
 property real gamingMetricY:0
 property real gamingMetricOpacity:1
 property var cfg: (typeof islandConfig==="object" && islandConfig) ? islandConfig : ({})
 readonly property string focusMode: (cfg?.appearance?.focus_mode) ? String(cfg.appearance.focus_mode) : "multimidia"
 readonly property string pinnedTeam: (cfg?.pinned_team) ? String(cfg.pinned_team).trim() : ""
 readonly property bool dotOnly: focusMode === "dot"
 readonly property var gamingData: gamingPreview ? ({active:true, game:"Roblox", cpu:38, gpu:64, ram:57, fps:144, hz:144, ram_used:9.1, ram_total:16, cpu_ghz:4.2, session_sec:1485}) : (r.s.gaming || ({active:false}))
 readonly property bool gamingActive: !!(gamingData && gamingData.active)
 readonly property bool showGamingPill: r.gamingActive && !r.dotOnly && !r.privacyOnly && !r.notice && !r.musicIntro && (r.focusMode === "jogos" || (!r.match && (!r.media || !r.s.media.playing)) || r.gamingPreview)
 Timer{id:gamingFlipTimer;interval:2500;repeat:true;running:r.gamingActive&&!r.open;onTriggered:gamingFlipAnim.restart()}
 SequentialAnimation {
  id: gamingFlipAnim
  ParallelAnimation {
   NumberAnimation { target: r; property: "gamingMetricY"; to: 12; duration: 150; easing.type: Easing.InCubic }
   NumberAnimation { target: r; property: "gamingMetricOpacity"; to: 0; duration: 150; easing.type: Easing.InCubic }
  }
  ScriptAction {
   script: {
    r.gamingShowFps = !r.gamingShowFps
    r.gamingMetricY = -12
   }
  }
  ParallelAnimation {
   NumberAnimation { target: r; property: "gamingMetricY"; to: 0; duration: 220; easing.type: Easing.OutCubic }
   NumberAnimation { target: r; property: "gamingMetricOpacity"; to: 1; duration: 220; easing.type: Easing.OutCubic }
  }
 }
 Timer{id:gamingPreviewEnd;interval:15000;onTriggered:r.gamingPreview=false}
 property bool miniShowArtist:false
 property real miniMediaY:0
 property real miniMediaX:0
 property real miniMediaOpacity:1
 readonly property bool miniMediaActive: !r.privacyOnly && !r.match && !r.notice && r.media && !!r.s.media.title && !!r.s.media.artist && !r.fadingText
 readonly property bool miniTextRunning: !r.open && r.miniMediaActive && !(r.gamingActive && !r.privacyOnly && !r.match && !r.notice)
 readonly property bool miniNeedsScroll: miniMediaActive && miniSummaryNote.implicitWidth > miniTextBox.width + 2
 Timer{id:miniMediaTimer;interval:10000;repeat:true;running:r.miniTextRunning && !r.miniNeedsScroll;onTriggered:miniMediaSwapAnim.restart()}
 SequentialAnimation {
  id: miniScrollAnim
  running: r.miniTextRunning && r.miniNeedsScroll
  loops: 1
  PauseAnimation { duration: 2000 }
  NumberAnimation {
   target: r
   property: "miniMediaX"
   from: 0
   to: -Math.max(1, miniSummaryNote.implicitWidth + 8)
   duration: Math.max(1800, Math.round(miniSummaryNote.implicitWidth * 22))
   easing.type: Easing.Linear
  }
  ScriptAction {
   script: {
    r.miniShowArtist = !r.miniShowArtist
    r.miniMediaX = 0
    r.miniMediaY = -10
    r.miniMediaOpacity = 0
   }
  }
  ParallelAnimation {
   NumberAnimation { target: r; property: "miniMediaY"; to: 0; duration: 220; easing.type: Easing.OutCubic }
   NumberAnimation { target: r; property: "miniMediaOpacity"; to: 1; duration: 220; easing.type: Easing.OutCubic }
  }
 }
 SequentialAnimation {
  id: miniMediaSwapAnim
  ParallelAnimation {
   NumberAnimation { target: r; property: "miniMediaY"; to: 12; duration: 180; easing.type: Easing.InCubic }
   NumberAnimation { target: r; property: "miniMediaOpacity"; to: 0; duration: 180; easing.type: Easing.InCubic }
  }
  ScriptAction {
   script: {
    r.miniShowArtist = !r.miniShowArtist
    r.miniMediaX = 0
    r.miniMediaY = -12
   }
  }
  ParallelAnimation {
   NumberAnimation { target: r; property: "miniMediaY"; to: 0; duration: 240; easing.type: Easing.OutCubic }
   NumberAnimation { target: r; property: "miniMediaOpacity"; to: 1; duration: 240; easing.type: Easing.OutCubic }
  }
 }
 readonly property var deviceList: (r.s.devices && r.s.devices.length) ? r.s.devices : [{name:"Computador", battery:(r.s.battery>=0?r.s.battery:100), kind:"pc"}]
 property int deviceIndex: 0
 readonly property var activeDevice: deviceList[deviceIndex % Math.max(1, deviceList.length)]
 property real displayedCharge: activeDevice ? Number(activeDevice.battery ?? 100) : 100
 property real deviceTextY: 0
 property real deviceTextOpacity: 1
 onPlayerViewChanged: {
  if (open && playerView) musicReturnTimer.restart()
  else musicReturnTimer.stop()
 }
 onOpenChanged: {
  if (!open) { pregameControls = false; fastReveal = false; musicIntro = false; musicIntroTimer.stop(); introMetaShortTimer.stop(); introMetaAnim.stop(); musicReturnTimer.stop(); if (launcherMode) closeLauncher(false) }
  else {
   if (closePhase) interruptClose()
   if (playerView) musicReturnTimer.restart()
  }
 }
 Timer {
  id: musicReturnTimer
  interval: 5000
  onTriggered: if (r.open && r.playerView && !seekTrackWrap.dragging) r.manualTools = true
 }
 Timer {
  id: deviceCycleTimer
  interval: 4200
  repeat: true
  running: r.open && !r.playerView && r.deviceList.length > 1 && !r.updatingActive
  onTriggered: deviceSwapAnim.restart()
 }
 SequentialAnimation {
  id: deviceSwapAnim
  ParallelAnimation {
   NumberAnimation { target: r; property: "deviceTextY"; to: 14; duration: 180; easing.type: Easing.InCubic }
   NumberAnimation { target: r; property: "deviceTextOpacity"; to: 0; duration: 180; easing.type: Easing.InCubic }
  }
  ScriptAction {
   script: {
    r.deviceIndex = (r.deviceIndex + 1) % Math.max(1, r.deviceList.length)
    r.displayedCharge = 0
    r.deviceTextY = -12
   }
  }
  ParallelAnimation {
   NumberAnimation { target: r; property: "deviceTextY"; to: 0; duration: 240; easing.type: Easing.OutCubic }
   NumberAnimation { target: r; property: "deviceTextOpacity"; to: 1; duration: 240; easing.type: Easing.OutCubic }
  }
  NumberAnimation {
   target: r
   property: "displayedCharge"
   to: r.activeDevice ? Number(r.activeDevice.battery ?? 100) : 100
   duration: 680
   easing.type: Easing.OutQuint
  }
 }
 property real updateRatio:0
 property string updateVersion:""
 property string updateStage:"download"
 property bool updateClockSettled:false
 Timer{id:updateClockTimer;interval:70;onTriggered:r.updateClockSettled=true}
 Timer{id:updatePreviewTimer;interval:120;repeat:true;onTriggered:{
  if(r.updateRatio<0.80){
   r.updateStage="download"
   r.updateRatio=Math.min(0.80,r.updateRatio+0.04)
  }else if(r.updateRatio<1.0){
   r.updateStage="install"
   r.updateRatio=Math.min(1.0,r.updateRatio+0.05)
  }else{
   stop()
   updatePreviewEnd.restart()
  }
 }}
 Timer{id:updatePreviewEnd;interval:1100;onTriggered:{r.updatingActive=false;r.updateClockSettled=false;if(!over.hovered&&!r.ringing&&!r.stormMessage&&!r.spotlight)r.collapse()}}
 Timer{id:stormTimer;interval:22000;onTriggered:{if(r.open&&!over.hovered&&!r.spotlight&&!incoming.call){r.finishStorm=true;r.collapse();return}r.stormMessage="";if(!over.hovered&&!r.ringing&&!r.stormMessage&&!r.spotlight)r.open=false}}
 property string notice:""
 property double since:0
 property double now:Date.now()
 readonly property bool media: !!s.media.service
 readonly property string elapsed: {let t=Math.max(0,Math.floor((now-since)/1000));return Math.floor(t/60)+":"+String(t%60).padStart(2,"0")}
 // Keep decoded badges alive across polling, card changes and the final whistle.
 property var warmBadges:[]
 function warmTeams(urls){
    const recent=urls.filter((url,index)=>url && urls.indexOf(url)===index)
    const next=recent.concat(warmBadges.filter(url=>!recent.includes(url))).slice(0,64)
    if(next.join("|")!==warmBadges.join("|"))warmBadges=next
 }
 Repeater {
    model:r.warmBadges
    Image {required property string modelData;visible:false;asynchronous:true;cache:true
        mipmap:true;source:modelData}
 }
 property var upcomingFinal:null
 readonly property bool miniFinal:!!upcomingFinal && !open && !spotlight && !privacyOnly && !notice && !ringing && !stormMessage
 readonly property int finalSeconds:upcomingFinal?Math.max(0,Math.ceil((Date.parse(upcomingFinal.date)-footballNow)/1000)):0
 function countdownText(seconds){
    const two=n=>String(n).padStart(2,"0")
    return (seconds>=3600?Math.floor(seconds/3600)+":":"")+two(Math.floor(seconds/60)%60)+":"+two(seconds%60)
 }
 property bool pregameControls:false
 readonly property bool controlsHeader:!!pregame && pregameControls && !stormMessage && !ringing
 readonly property var pregame:spotlight?.pregame?spotlight:(!spotlight && open && !privacyOnly?upcomingFinal:null)
 property var matches: []
 property bool historyLoaded:false
 property bool fetching:false
 property int matchIndex: 0
 property var spotlight:null
 Timer {id:weatherQueue;interval:1000;repeat:true;onTriggered:{if(!r.queue.length)stop();else if(!r.spotlight&&!r.stormMessage&&!r.ringing){stop();r.nextMoment()}}}
 property var queue:[]
 property var rankings:[]
 property int victoryPhase:0
 readonly property bool celebrating: !!spotlight?.final && (!!spotlight.qualified || (!!spotlight.table && Number(spotlight.home.goals)!==Number(spotlight.away.goals)))
 readonly property bool drawn: !!spotlight?.final && !!spotlight.table && !celebrating && spotlight.home.pen == null && spotlight.away.pen == null
 property bool tableStage:false
 readonly property var match: (spotlight?.thermal||spotlight?.weather)?null:spotlight || (matches.length && (open || focusMode === "futebol" || (focusMode === "jogos" && !r.gamingActive) || !!r.pinnedTeam) ? matches[matchIndex % matches.length] : null)
 property bool betweenCards:false
 Timer { id:handoff; interval:200; onTriggered:r.betweenCards=false }
 function nextMoment(){
    miniWeather=false
    if(spotlight?.final && queue.length){
      betweenCards=true
      handoff.restart()
    }
    if(!queue.length){if(open&&!ringing&&!stormMessage){finishMoment=true;collapse();return}spotlight=null;tableStage=false;r.open=r.ringing||!!r.stormMessage;return}
    if(closePhase)interruptClose()
    dismiss.stop();open=true;victoryPhase=0;spotlight=queue[0];queue=queue.slice(1);tableStage=false;rankings=[]
    if(spotlight.qualified && !spotlight.demo) lookupBracket(spotlight)
    if(spotlight.demo)rankings=spotlight.rows||[];
    if(!spotlight.demo && spotlight.final && spotlight.table) {
      const game=spotlight.id,req=new XMLHttpRequest()
      req.open("GET","https://site.api.espn.com/apis/site/v2/sports/soccer/all/summary?event="+encodeURIComponent(game))
      req.onreadystatechange=function(){if(req.readyState!==4||!spotlight||spotlight.id!==game)return
        try{const groups=JSON.parse(req.responseText).standings.groups
          for(const g of groups){const entries=g.standings.entries
            const target=Number(spotlight.away.goals)>Number(spotlight.home.goals)?spotlight.away:spotlight.home;const pos=entries.findIndex(e=>String(e.id)===String(target.id))
            if(pos<0)continue
            const start=Math.max(0,Math.min(pos-1,entries.length-4))
            rankings=((celebrating||drawn)?entries:entries.slice(start,start+4)).map(e=>({id:e.id,name:e.team,logo:e.logo?.[0]?.href||"",rank:e.stats.find(t=>t.name==="rank")?.displayValue||"—",points:e.stats.find(t=>t.name==="points")?.displayValue||"—"}));warmTeams(rankings.map(row=>row.logo));break}
        }catch(err){}}
      req.send()
    }
    moment.interval=spotlight.review?6500:spotlight.pregame?12000:spotlight.weather?5500:spotlight.thermal?7000:spotlight.substitution?6000:spotlight.booking?5500:spotlight.goal?(spotlight.goal.player?6900:3500):(celebrating||drawn)?1800:spotlight.final?5500:6500;moment.restart()
 }
 property bool miniWeather:false
 Timer{id:moment;onTriggered:{
  if(spotlight?.weather && !queue.length && !ringing && !stormMessage){
   if(!miniWeather){miniWeather=true;r.open=false;interval=4000;restart();return}
   if(!over.hovered){finishMoment=true;collapse(true);return}
  }
  if(spotlight?.alertKey){
   const saved=JSON.parse(history.snapshot)
   saved.pending=(saved.pending||[]).filter(g=>g.alertKey!==spotlight.alertKey)
   saveHistory(saved)
   if(spotlight.goal)console.info("Gol exibido:",spotlight.goal.club,spotlight.goal.player,spotlight.goal.minute)
  }
  if(drawn){
   if(victoryPhase<2 || (victoryPhase===2 && rankings.length)){
    victoryPhase++; interval=[0,1750,750,6200][victoryPhase]; restart()
   }else nextMoment()
   return
  }
  if(celebrating){if(victoryPhase<3 || (victoryPhase===3&&(rankings.length||spotlight.qualified))){victoryPhase++;interval=[0,900,2800,1600,6200][victoryPhase];restart()}else nextMoment();return}if(spotlight?.final&&!tableStage&&rankings.length){tableStage=true;open=true;interval=7500;restart()}else nextMoment()}}

 function lookupBracket(game){
    const request=new XMLHttpRequest()
    request.open("GET","https://site.api.espn.com/apis/site/v2/sports/soccer/all/teams/"+encodeURIComponent(game.qualified)+"/schedule?season="+encodeURIComponent(game.year))
    request.onreadystatechange=function(){
      if(request.readyState!==4 || spotlight?.id!==game.id || request.status!==200)return
      try{
        const events=JSON.parse(request.responseText).events
        const current=events.find(e=>String(e.id)===String(game.id))
        const next=events.find(e=>String(e.league?.id)===String(game.leagueId) && e.date>game.date && game.nextStage && Scores.roundName(e.seasonType?.name)===game.nextStage)
        const opponent=next?.competitions?.[0]?.competitors?.find(t=>String(t.id)!==game.qualified)?.team
        spotlight=Object.assign({},game,{cup:game.cup||current?.league?.name||"",opponentLogo:opponent?.logos?.[0]?.href||opponent?.logo||"",opponent:opponent?.shortDisplayName||opponent?.displayName||""})
      }catch(error){}
    }
    request.send()
 }
 Core.Settings {
    id:history
    location:Core.StandardPaths.writableLocation(Core.StandardPaths.AppConfigLocation)+"/football.ini"
    property string snapshot:"{}"
 }
 function saveHistory(snapshot){history.snapshot=JSON.stringify(snapshot);history.sync()}
 Core.Settings {
    id:playerPreferences
    location:history.location
    category:"Favorites"
    property list<string> playerIds:[]
 }
 property bool loadingSubs:false
 function pollSubstitutions(){
    const game=matches[matchIndex % Math.max(1,matches.length)]
    if(!game || loadingSubs)return
    loadingSubs=true
    const req=new XMLHttpRequest()
    req.open("GET","https://site.api.espn.com/apis/site/v2/sports/soccer/all/summary?event="+encodeURIComponent(game.id))
    req.onreadystatechange=function(){
      if(req.readyState!==4)return
      loadingSubs=false
      if(req.status!==200 || !matches.some(m=>m.id===game.id))return
      try{
        const detail=JSON.parse(req.responseText)
        phoneMatchDetails=Object.assign({},phoneMatchDetails,{[game.id]:{
            stats:PhoneFootball.statistics(game,detail),
            scorers:PhoneFootball.scorers(game,detail.keyEvents)
        }})
        const events=detail.keyEvents||[]
        if(!Array.isArray(events))return
        const saved=JSON.parse(history.snapshot)
        const ledgers=saved.substitutions||{}
        const seen=ledgers[game.id]||{}
        const alerts=Scores.substitutionAlerts(game,events,Array.from(playerPreferences.playerIds),seen,!!ledgers[game.id])
        if(Array.isArray(detail.commentary)){
            const checked=seen.varInitialized===true
            alerts.push(...Scores.cancelledGoals(game,detail.commentary,seen,checked))
            alerts.push(...Scores.revisedCards(game,detail.commentary,seen,seen.cardReviewInitialized===true))
            seen.cardReviewInitialized=true
            seen.varInitialized=true
        }
        saved.substitutions=Object.assign(ledgers,{[game.id]:seen})
        saved.pending=(saved.pending||[]).concat(alerts)
        saveHistory(saved)
        queue=queue.concat(alerts)
        if(!spotlight && queue.length)nextMoment()
      }catch(error){console.warn("Substituições:",String(error))}
    }
    req.send()
 }
 property bool announcePinnedSearch:false
 property bool pendingScoreReload:false
 function reloadScores(){
    if(fetching){pendingScoreReload=true;return}
    fetching=true
    pendingScoreReload=false
    const req=new XMLHttpRequest()
    req.open("GET","https://site.api.espn.com/apis/site/v2/sports/soccer/all/scoreboard?limit=1000")
    req.onreadystatechange=function(){
        if(req.readyState!==XMLHttpRequest.DONE)return
        fetching=false
        try {
            const events=JSON.parse(req.responseText).events
            const pinned=r.pinnedTeam
            const candidates=Scores.select(events,"in",pinned)
            const timestamp=Date.now()
            const saved=JSON.parse(history.snapshot)
            const results=Scores.liveSelection(candidates,pinned ? "" : (saved.lockedId || saved.liveFinalId))
            const scheduled=Scores.select(events,"pre").filter(m=>m.stage==="FINAL" && m.cup &&
                Date.parse(m.date)<=timestamp+2*3600000 &&
                !/postpon|cancel|suspend|abandon/i.test(m.clockState)).sort((a,b)=>Date.parse(a.date)-Date.parse(b.date))
            const missing=upcomingFinal && !events.some(e=>e.id===upcomingFinal.id)
            const upcoming=missing?upcomingFinal:scheduled[0]||null
            if(upcomingFinal?.id!==upcoming?.id || upcomingFinal?.date!==upcoming?.date)upcomingFinal=upcoming
            const preKey=upcoming?upcoming.id+"/"+upcoming.date:""
            const previews=upcoming && preKey!==saved.preKey?[Object.assign({},upcoming,{pregame:true})]:[]
            const previous=saved.scores||{}
            const pending=saved.pending||[]
            const restoring=!r.historyLoaded
            for(const game of results) Scores.syncClock(game,matches.find(old=>old.id===game.id),timestamp)
            const starts=results.filter(m=>!previous[m.id] && !matches.some(o=>o.id===m.id))
            const finals=Scores.select(events,"post").filter(m=>matches.some(o=>o.id===m.id)||previous[m.id]).map(m=>Object.assign({},m,{final:true}))
            const cards=[]
            const ledgers={}
            const goals=[]
            const eventsById=new Map(events.map(e=>[e.id,e]))
            for(const m of results.concat(finals)){
                const matchPlays=eventsById.get(m.id)?.competitions?.[0]?.details
                m.scorers=PhoneFootball.scorers(m,matchPlays)
                const prev=matches.find(old=>old.id===m.id)||previous[m.id]||
                    (m.id==="401882796" && restoring ? {home:{goals:0},away:{goals:0}} : null)
                const oldLedger=saved.cards?.[m.id]
                const ledger=oldLedger?.version===2?oldLedger:{version:2,seen:{}}
                cards.push(...Scores.cardUpdates(m,matchPlays,ledger,oldLedger?.version===2))
                if(!m.final)ledgers[m.id]=ledger
                goals.push(...Scores.newGoals(prev,m,matchPlays))
            }
            const active={}
            const summaries=[]
            for(const m of results){
                const last=previous[m.id]?.summaryAt || timestamp
                const due=timestamp-last>=30*60*1000
                active[m.id]={home:{goals:m.home.goals},away:{goals:m.away.goals},summaryAt:due?timestamp:last}
                if(due && r.focusMode !== "futebol" && r.focusMode !== "jogos" && !goals.concat(cards).some(event=>event.id===m.id))summaries.push(m)
            }
            for(const g of goals)g.alertKey=g.id+"/"+g.goal.club+"/"+g.goal.minute+"/"+g.goal.seconds+"/"+timestamp+"/"+goals.indexOf(g)
            const subHistory={}
            for(const id of Object.keys(active))if(saved.substitutions?.[id])subHistory[id]=saved.substitutions[id]
            saveHistory({preKey:preKey,lockedId:results[0]?.id||"",substitutions:subHistory,scores:active,cards:ledgers,pending:pending.concat(goals,cards)})
            queue=queue.concat(restoring?pending:[],goals,cards,finals,starts,summaries,previews)
            r.historyLoaded=true
            const badges=[]
            for(const m of results.concat(finals,scheduled))badges.push(m.home.logo,m.away.logo)
            if(badges.length)warmTeams(badges)
            const currentDetails={}
            for(const m of results.concat(finals,queue,spotlight||[])){
                if(phoneMatchDetails[m.id])currentDetails[m.id]=phoneMatchDetails[m.id]
            }
            phoneMatchDetails=currentDetails
            matches=results
            if(r.announcePinnedSearch){
                r.announcePinnedSearch=false
                if(pinned){
                    const pLive=results.find(m=>m.pinned)
                    if(pLive)r.toast("Placar: "+pLive.home.name+" "+pLive.home.goals+" × "+pLive.away.goals+" "+pLive.away.name)
                    else {
                        const pPre=Scores.select(events,"pre",pinned).filter(m=>m.pinned)
                        const pPost=Scores.select(events,"post",pinned).filter(m=>m.pinned)
                        if(pPre.length){
                            const dt=new Date(Date.parse(pPre[0].date))
                            const hm=String(dt.getHours()).padStart(2,"0")+":"+String(dt.getMinutes()).padStart(2,"0")
                            r.toast("Sem jogo ao vivo · Próx: "+pPre[0].home.name+" × "+pPre[0].away.name+" ("+hm+")")
                        } else if(pPost.length){
                            r.toast("Último de "+pinned+": "+pPost[0].home.name+" "+pPost[0].home.goals+" × "+pPost[0].away.goals+" "+pPost[0].away.name)
                        } else {
                            r.toast("Nenhum jogo de "+pinned+" encontrado hoje")
                        }
                    }
                } else {
                    r.toast("Placar em modo automático")
                }
            }
            pollSubstitutions()
            if(!spotlight&&queue.length)nextMoment()
        } catch(e){}
        if(pendingScoreReload)reloadScores()
    }
    req.send()
 }
 Timer{interval:(r.matches.length || (r.upcomingFinal && r.finalSeconds===0))?5000:45000;running:!islandSmokeTest;repeat:true;triggeredOnStart:true;onTriggered:r.reloadScores()}
 property double footballNow:Date.now()
 Timer { interval:1000; running:r.matches.length>0 || !!r.upcomingFinal; repeat:true; triggeredOnStart:true; onTriggered:r.footballNow=Date.now() }
 readonly property string matchClock: Scores.clockLabel(match,footballNow)
 property int privacyPreview:0
  readonly property bool micIndicator:!!s.microphone || !!(privacyApps.microphone || []).length || privacyPreview===1 || privacyPreview===3
  readonly property bool cameraIndicator:!!s.camera || !!(privacyApps.camera || []).length || privacyPreview>=2
 property string lastCompactText:""
 property string fadingText:""
 property real privacyOpacity:1
 readonly property int privacyBits:(micIndicator?1:0)+(cameraIndicator?2:0)
  onPrivacyBitsChanged:if(privacyBits && !open){if(closePhase)interruptClose();privacyEntry.restart();privacyTimer.restart()}
 NumberAnimation {id:privacyEntry;target:r;property:"privacyOpacity";from:0.12;to:1;duration:260;easing.type:Easing.OutSine}
 onSummaryChanged:{
    if(summary){lastCompactText=summary;if(!open && fadingText && closePhase)interruptClose();fadingText=""}
    else if(!open && !closePhase && lastCompactText){
        heldWidth=width;fadingText=lastCompactText;lastCompactText="";collapse(true)
    }
 }
  readonly property string privacyLabel: {
    if (micIndicator && cameraIndicator) return "Microfone e câmera em uso"
    if (micIndicator) return (privacyApps.microphone || []).length ? privacyApps.microphone[0] + " · microfone" : "Microfone em uso"
    if (cameraIndicator) return (privacyApps.camera || []).length ? privacyApps.camera[0] + " · câmera" : "Câmera em uso"
    return ""
  }
 readonly property bool privacyOnly:!!privacyLabel && !stormMessage && (privacyPreview>0 || (!notice && !spotlight && !ringing &&
     (privacyTimer.running || (!match && !s.call && !s.screen && !s.low && !s.media.playing))))
 Timer {id:privacySequence;interval:3200;repeat:true;onTriggered:{
    if(r.privacyPreview<3)r.privacyPreview++
    else {stop();r.privacyPreview=0;if(r.spotlight||r.stormMessage)r.open=true}
 }}
 Timer{id:privacyTimer;interval:4000}
 readonly property string summary: privacyOnly?privacyLabel: notice || (match ? match.home.name+"  "+match.home.goals+" : "+match.away.goals+"  "+match.away.name+"   ·   "+matchClock : "") || (s.call?"Discord · "+elapsed:s.screen?"Captura de tela":s.low?"Bateria "+s.battery+"%":(media && (!matches.length || s.media.playing))?s.media.title:"")
 PaletteSample { id:albumColors; source:r.media ? (r.s.media.art||"") : "" }
 readonly property var paletteGame: (spotlight?.thermal||spotlight?.weather)?null:spotlight || matches[matchIndex % Math.max(matches.length,1)]
 PaletteSample {id:homeColors; source:r.paletteGame?.home.logo||""}
 PaletteSample {id:awayColors; source:r.paletteGame?.away.logo||""}
 function crestColor(colors,fallback){
  if(!colors.ready)return fallback
  const main=colors.dominant
  return main.hslSaturation<0.18 && colors.highlight.hslSaturation>0.3 ? colors.highlight : main
 }
 function shade(color,strength){
  const h = color.hslHue < 0 ? 0 : color.hslHue
  const s = Math.min(0.75, color.hslSaturation)
  const l = Math.min(0.36, color.hslLightness)
  const muted = Qt.hsla(h, s, l, 1)
  return Qt.tint("#0d0e14", Qt.rgba(muted.r, muted.g, muted.b, Math.min(0.65, strength)))
 }
 readonly property color homeInk:crestColor(homeColors,"#476271")
 readonly property color awayInk:crestColor(awayColors,"#725463")
 readonly property bool teamSkin:!!match && !stormMessage && !celebrating && !drawn && !notice
 readonly property bool musicSkin:!teamSkin && !stormMessage && !celebrating && !drawn && media && !!s.media.art && (open?playerView:(r.musicIntro || (!!summary && summary===s.media.title)))
 readonly property color coverInk:albumColors.ready?albumColors.dominant:albumAccent
 readonly property color baseLeft:privacyOnly?(micIndicator?"#17563f":"#163f4d"):teamSkin?shade(homeInk,0.53):musicSkin?shade(coverInk,0.55):open?shade(accent,0.13):"#000000"
 readonly property color baseRight:privacyOnly?(cameraIndicator?"#13575b":"#102d27"):teamSkin?shade(awayInk,0.39):musicSkin?shade(albumAccent,0.32):open?"#090a0e":"#000000"
 readonly property color albumAccent: albumColors.ready ? Qt.hsla(albumColors.highlight.hslHue < 0 ? 0 : albumColors.highlight.hslHue, albumColors.highlight.hslSaturation, Math.max(.68,Math.min(.83,albumColors.highlight.hslLightness)),1) : "#c1a0ff"
 readonly property color victoryGold: "#f3c56d"
 readonly property real scoreReveal: Math.max(0,Math.min(1,(width/392-0.70)/0.23))
 property color accent: stormMessage ? "#ff716c" : drawn ? "#64748b" : celebrating ? victoryGold : s.low ? "#ffad60" : s.call ? "#78ecc5" : s.screen || s.audio ? "#ff8e9c" : (gamingActive && !playerView) ? "#8ff0bb" : media ? albumAccent : "#8cb7ff"
 Behavior on accent { ColorAnimation {duration:420} }
 property int closePhase:0
 property real contentAlpha:1
 property real orbit:0
 property real glow:0
 property color closingLeft:"black"
 property color closingRight:"black"
 property bool finishMoment:false
 property bool finishStorm:false
 function collapse(compact){
    if((!open && !compact) || closePhase)return
    closingLeft=leftStop.color
    closingRight=rightStop.color
    closePhase=1
    closeSequence.restart()
 }
 function interruptClose(){
    closeSequence.stop()
    resumeCompact.stop()
    closePhase=0;contentAlpha=1;glow=0;orbit=0
    finishMoment=false;finishStorm=false
 }
 Timer {id:resumeCompact;interval:3600;onTriggered:{r.closePhase=0;r.contentAlpha=1}}
 SequentialAnimation {
    id:closeSequence
    NumberAnimation {target:r;property:"contentAlpha";to:0;duration:160}
    ScriptAction {script:{
      r.closePhase=2;r.open=false
      r.fadingText=""
      if(r.finishMoment){r.miniWeather=false;r.spotlight=null;r.tableStage=false;r.finishMoment=false}
      if(r.finishStorm){r.stormMessage="";r.finishStorm=false}
    }}
    PauseAnimation {duration:330}
    ScriptAction {script:{r.closePhase=3;r.glow=1;r.orbit=0}}
    ParallelAnimation {
        NumberAnimation {target:r;property:"orbit";to:360;duration:680;easing.type:Easing.InOutSine}
        SequentialAnimation {
            PauseAnimation {duration:250}
            NumberAnimation {target:r;property:"glow";to:0;duration:430}
        }
    }
    ScriptAction {script:{r.closePhase=4;resumeCompact.restart()}}
 }
 // onOpenChanged handled above with musicReturnTimer
 property bool launcherMode: false
 property string launcherQuery: ""
 property int launcherIndex: 0
 property real launcherAnimOpacity: 1
 property real launcherAnimY: 0
 readonly property var filteredApps: {
  const q = (launcherQuery || "").trim()
  const src = r.allApps && r.allApps.length ? r.allApps : r.appLaunchers
  if (!q) return src.slice(0, 4).map(a => Object.assign({}, a, {kind: "app"}))
  const scored = []
  for (const app of src) {
   const s = Intel.matchScore(q, app.name || "")
   if (s >= 56) scored.push({score: s, app: Object.assign({}, app, {kind: "app"})})
  }
  scored.sort((a, b) => b.score - a.score)
  return scored.slice(0, 4).map(x => x.app)
 }
 readonly property var launcherItems: {
  const raw = (launcherQuery || "").trim()
  const q = Intel.normalize(raw)
  const apps = filteredApps || []
  const files = (q.length >= 2 ? (r.launcherFiles || []) : []).slice(0, 3)
  if (!raw) {
   return apps.concat([{name: "Abrir Island Config", kind: "action", iconText: "⚙", badge: "AÇÃO", actCmd: "config"}]).slice(0, 6)
  }
  const smart = Intel.buildSmartActions(raw, apps.length, files.length)
  if (smart.prioritize) {
   return smart.actions.concat(apps, files).slice(0, 7)
  }
  return apps.concat(files, smart.actions).slice(0, 7)
 }
 Timer {
  id: fileSearchTimer
  interval: 90
  onTriggered: if (r.launcherMode) islandBridge.searchFiles(r.launcherQuery)
 }
 ParallelAnimation {
  id: launcherOpenAnim
  NumberAnimation { target: r; property: "launcherAnimOpacity"; from: 0; to: 1; duration: 200; easing.type: Easing.OutCubic }
  NumberAnimation { target: r; property: "launcherAnimY"; from: -10; to: 0; duration: 220; easing.type: Easing.OutCubic }
 }
 Timer {
  id: launcherFocusTimer
  interval: 45
  onTriggered: {
   if (r.launcherMode) {
    islandBridge.setLauncherFocus(true)
    launcherInput.forceActiveFocus()
    launcherInput.cursorPosition = launcherInput.text.length
   }
  }
 }
 function openLauncher(initialText) {
  r.utilityPage = 0
  if (closePhase) interruptClose()
  dismiss.stop()
  r.musicIntro = false
  musicIntroTimer.stop()
  r.fastReveal = true
  r.launcherMode = true
  r.launcherQuery = String(initialText || "")
  r.launcherFiles = []
  r.launcherIndex = 0
  r.launcherAnimOpacity = 0
  r.launcherAnimY = -10
  r.open = true
  islandBridge.setLauncherFocus(true)
  launcherOpenAnim.restart()
  launcherInput.forceActiveFocus()
  launcherInput.cursorPosition = launcherInput.text.length
  launcherFocusTimer.restart()
  if (r.launcherQuery.trim().length >= 2) fileSearchTimer.restart()
 }
 function closeLauncher(collapseToo) {
  r.launcherMode = false
  r.launcherQuery = ""
  r.launcherFiles = []
  r.launcherIndex = 0
  fileSearchTimer.stop()
  islandBridge.setLauncherFocus(false)
  if (collapseToo && !over.hovered && !r.ringing && !r.stormMessage && !r.spotlight && !r.updatingActive) r.collapse()
 }
 function launchSelectedApp(idx) {
  const list = r.launcherItems
  if (!list || !list.length) return
  const item = list[Math.max(0, Math.min(idx, list.length - 1))]
  if (!item) return
  if (item.kind === "file") {
   islandBridge.openPath(item.path || "")
  } else if (item.kind === "action") {
   if (item.copyText) {
    islandBridge.copyText(item.copyText)
    r.closeLauncher(true)
    r.toast("Copiado: " + item.copyText)
    return
   }
   if (item.scoreboardTeam !== undefined) {
    islandBridge.setScoreboardTeam(item.scoreboardTeam)
   } else if (item.url) islandBridge.openUrl(item.url)
   else if (item.actCmd) islandBridge.act(item.actCmd, "")
  } else if (item.command) {
   islandBridge.openApp(item.command, item.arguments || "")
  }
  r.closeLauncher(true)
 }
 property bool fastReveal: false
 property bool musicIntro: false
 property real introCoverX: 140
 property real introCoverScale: 1
 property real introCoverOpacity: 1
 property real introTextX: 0
 property real introTextOpacity: 1
 property real introMetaY: 10
 property real introMetaOpacity: 0
 ParallelAnimation {
  id: introMetaAnim
  NumberAnimation { target: r; property: "introMetaY"; from: 10; to: 0; duration: 280; easing.type: Easing.OutCubic }
  NumberAnimation { target: r; property: "introMetaOpacity"; from: 0; to: 1; duration: 260; easing.type: Easing.OutCubic }
 }
 Timer {
  id: introMetaShortTimer
  interval: 700
  onTriggered: if (r.musicIntro) introMetaAnim.restart()
 }
 Timer {
  id: musicIntroTimer
  interval: introSpotTitle.overflow > 2 ? (650 + Math.max(1000, Math.round(introSpotTitle.overflow * 22)) + 2200) : 3800
  onTriggered: {
   if (r.musicIntro) {
    r.musicIntro = false
    r.manualTools = false
    r.fastReveal = false
    dismiss.restart()
   }
  }
 }
 SequentialAnimation {
  id: musicIntroAnim
  ParallelAnimation {
   NumberAnimation { target: r; property: "introCoverScale"; from: 0.65; to: 1.0; duration: 190; easing.type: Easing.OutBack }
   NumberAnimation { target: r; property: "introCoverOpacity"; from: 0; to: 1; duration: 150; easing.type: Easing.OutCubic }
  }
  PauseAnimation { duration: 140 }
  ParallelAnimation {
   NumberAnimation { target: r; property: "introCoverX"; from: 140; to: 0; duration: 300; easing.type: Easing.OutCubic }
   SequentialAnimation {
    PauseAnimation { duration: 70 }
    ParallelAnimation {
     NumberAnimation { target: r; property: "introTextX"; from: 28; to: 0; duration: 260; easing.type: Easing.OutCubic }
     NumberAnimation { target: r; property: "introTextOpacity"; from: 0; to: 1; duration: 220; easing.type: Easing.OutCubic }
    }
   }
  }
 }
 function startMusicIntro() {
  if (closePhase) interruptClose()
  dismiss.stop()
  introMetaShortTimer.stop()
  introMetaAnim.stop()
  r.musicIntro = true
  r.manualTools = false
  r.fastReveal = true
  r.introCoverX = 140
  r.introCoverScale = 0.65
  r.introCoverOpacity = 0
  r.introTextX = 28
  r.introTextOpacity = 0
  r.introMetaY = 10
  r.introMetaOpacity = 0
  r.open = true
  musicIntroAnim.restart()
  musicIntroTimer.restart()
  if (introSpotTitle.overflow <= 2) introMetaShortTimer.restart()
 }
 property real spread: open ? 1 : 0
 property real unfold: open ? 1 : 0
 Behavior on spread { NumberAnimation { duration: r.open ? (r.fastReveal ? 180 : 320) : 240; easing.type: r.open ? (r.fastReveal ? Easing.OutCubic : Easing.OutQuint) : Easing.InOutCubic } }
 Behavior on unfold { NumberAnimation { duration: r.open ? (r.fastReveal ? 180 : 340) : 220; easing.type: r.open ? (r.fastReveal ? Easing.OutCubic : Easing.OutQuint) : Easing.InOutCubic } }
 property real heldWidth:152
  property real baseWidth: closePhase>=2?20:privacyOnly?286:r.dotOnly?20:miniFinal?(finalSeconds>=3600?100:82):miniWeather?96:fadingText?heldWidth:r.showGamingPill ? 268 : summary ? (privacyLabel?280:246) : 20
 Behavior on baseWidth { NumberAnimation { duration: 240; easing.type: Easing.OutQuint } }
 width: Math.round(baseWidth+(392-baseWidth)*spread)
  height:7+Math.round((closePhase>=2?20:privacyOnly?30:r.dotOnly?20:miniFinal?(finalSeconds>=3600?27:27):miniWeather?32:r.showGamingPill?34:summary?38:20)*(1-unfold)+((r.utilityActive?utilityDeck.implicitHeight:r.launcherMode&&!r.stormMessage?launcherPane.implicitHeight:r.musicIntro&&!r.stormMessage?104:r.updatingActive?updatingPane.implicitHeight:ringing?incoming.implicitHeight:inmet?bulletin.implicitHeight:controlsHeader?pane.implicitHeight+30:pregame&&!stormMessage?112:spotlight?.weather&&!stormMessage?74:(spotlight?.review||spotlight?.thermal||spotlight?.goal||spotlight?.substitution||spotlight?.booking)&&!stormMessage?127:celebrating&&!stormMessage?victory.implicitHeight:drawn&&!stormMessage?draw.implicitHeight:pane.implicitHeight)+28)*unfold)
 Behavior on height { enabled: r.open && !r.closePhase; NumberAnimation { duration: 220; easing.type: Easing.OutCubic } }
 Component.onCompleted: reveal()
 function reveal(){if(closePhase)interruptClose();open=true;dismiss.restart()}
 function toast(t){notice=t;clear.restart();reveal()}
 Timer{id:clear;interval:5000;onTriggered:r.notice=""}
 Timer{interval:1000;running:r.s.call===true;repeat:true;onTriggered:r.now=Date.now()}
  Timer{id:dismiss;interval:5000;onTriggered:if(!over.hovered&&!r.ringing&&!r.stormMessage&&!r.spotlight&&!r.updatingActive&&!(r.utilityActive&&r.utilityPage===2))r.collapse()}
 property var heatState: ({})
 function checkHeat(v){
    const now=Date.now()
    for(const chip of ["CPU","GPU"]){
        const sample=v.thermal?.[chip]
        const state=heatState[chip] || {since:0, alerted:false}
        heatState[chip]=state
        if(!sample){state.since=0;continue}
        if(chip==="CPU"){
            const last=r.s.thermal?.CPU
            sample.usage=last && sample.ticks>last.ticks ?
                Math.min(100,Math.max(0,100*(1-(sample.idle-last.idle)/(sample.ticks-last.ticks)))) : null
        }
        const limit=chip==="CPU"?90:85
        if(sample.temp<limit-5)state.alerted=false
        if(sample.temp<limit){state.since=0;continue}
        if(!state.since)state.since=now
        if(!state.alerted && now-state.since>=10000){
            state.alerted=true
            r.queue=[{thermal:chip}].concat(r.queue)
            if(!r.spotlight)r.nextMoment()
        }
    }
 }
 Connections{
  target:islandBridge
   function onUtilityUpdated(data){r.utilityState=data||({})}
   function onUtilityWeather(data){r.utilityWeatherState=data||({})}
   function onUtilityRequested(){
    if(r.closePhase)r.interruptClose()
    if(r.launcherMode)r.closeLauncher(false)
    r.musicIntro=false;musicIntroTimer.stop()
    r.utilityPage=1;r.open=true;dismiss.restart()
   }
  function onFocused(game){r.open=!game && (!!r.stormMessage || !!r.spotlight);dismiss.stop()}
  function onStorm(message){
    if(message.startsWith("hourly-weather:")){
      const weather=JSON.parse(message.slice(15))
      r.queue=r.queue.filter(item=>!item.weather).concat([{weather:weather}])
      if(!r.spotlight && !r.stormMessage && !r.ringing)r.nextMoment()
      else weatherQueue.start()
      return
    }
    if(r.closePhase)r.interruptClose()
    if(message==="preview:card-review"){
      r.queue=[{id:"card-review-demo",demo:true,home:{},away:{},review:{original:"yellow",applied:"red",player:"Curtis Jones (Liverpool)",minute:"",demo:true}}].concat(r.queue)
      if(!r.spotlight)r.nextMoment();return
    }
    if(message==="preview:reviews" || message==="preview:neutral-review"){
      const clips=(message==="preview:neutral-review"?[""]:["Impedimento","Falta","Toque de mão",""]).map(reason=>({id:"var-demo",demo:true,home:{},away:{},review:{reason,minute:"",demo:true}}))
      r.queue=clips.concat(r.queue);if(!r.spotlight)r.nextMoment();return
    }
    if(message==="preview:gaming"){
      r.gamingPreview=true;r.manualTools=true;r.open=true;dismiss.restart();gamingPreviewEnd.restart();return
    }
    if(message==="preview:updating"){
      r.updatingActive=true;r.updateRatio=0;r.updateVersion="1.0.9";r.updateStage="download"
      r.updateClockSettled=false;r.open=true;dismiss.stop()
      updateClockTimer.restart();updatePreviewTimer.restart();return
    }
    if(message==="preview:privacy"){r.open=false;r.privacyPreview=1;privacySequence.restart();return}
    if(message==="preview:thermal"){
      const demos=[{thermal:"CPU",demo:true,reading:{temp:93,usage:88}},{thermal:"GPU",demo:true,reading:{temp:87,usage:96}}]
      r.queue=demos.concat(r.queue);if(!r.spotlight)r.nextMoment();return
    }
    bulletin.expanded=false;r.stormMessage=message;r.open=true;dismiss.stop();stormTimer.restart()}
  function onPreview(){
    dismiss.stop();r.open=true
    const side=(id,name,goals)=>({id:id,name:name,goals:goals,logo:Qt.resolvedUrl("crests/"+id+".png").toString()})
    const quarters={id:"preview-quarter",demo:true,stage:"QUARTAS DE FINAL",nextStage:"SEMIFINAL",leg:"Volta",home:side("83","Barcelona","1"),away:side("86","Real Madrid","1"),cup:"Champions League",clock:"89′"}
    const shootout=Object.assign({},quarters,{final:true,qualified:"83",opponent:"Atlético de Madrid",opponentLogo:side("1068","","").logo,otherTie:[side("1068","Atlético de Madrid","2"),side("244","Real Betis","1")],home:Object.assign({},quarters.home,{pen:4}),away:Object.assign({},quarters.away,{pen:3})})
    const finalDemo={id:"preview-final",demo:true,final:true,stage:"FINAL",qualified:"83",home:side("83","Barcelona","2"),away:side("1068","Atlético de Madrid","1"),cup:"Champions League"}
    const goalDemo=Object.assign({},quarters,{goal:{club:"Barcelona",logo:quarters.home.logo,minute:"89′",penalty:true,player:"Robert Lewandowski",athlete:"125824"}})
    const cardDemo=Object.assign({},quarters,{booking:{kind:"second",minute:"78′",player:"Robert Lewandowski",athlete:"125824",club:"Barcelona",logo:quarters.home.logo}})
    const singleCard=(kind,minute)=>Object.assign({},cardDemo,{
      booking:Object.assign({},cardDemo.booking,{kind:kind,minute:minute})
    })
    const subDemo=(incoming,minute)=>Object.assign({},quarters,{substitution:Object.assign({},cardDemo.booking,{incoming,minute})})
    const drawDemo=Object.assign({},quarters,{id:"preview-draw",final:true,table:true,home:side("83","Barcelona","1"),away:side("86","Real Madrid","1")})
    const pregameDemo=Object.assign({},quarters,{id:"preview-pregame",pregame:true,date:new Date(Date.now()+900000).toISOString()})
    r.queue=r.queue.concat([pregameDemo,subDemo(true,"58′"),subDemo(false,"85′"),singleCard("yellow","32′"),singleCard("red","65′"),cardDemo,goalDemo,quarters,shootout,drawDemo,finalDemo]);if(!r.spotlight)r.nextMoment()
  }
  function onConfigChanged(c){
   const prevPinned = r.pinnedTeam
   r.cfg=c||({})
   const nextPinned = (c?.pinned_team) ? String(c.pinned_team).trim() : ""
   if(nextPinned !== prevPinned){
    r.announcePinnedSearch = true
    r.reloadScores()
   }
  }
  function onUpdateAvailable(ver){
   r.availableUpdate=String(ver||"")
   if(r.availableUpdate)r.reveal()
  }
  function onUpdateProgress(info){
   const active=!!info.active
   if(active){
    if(r.closePhase)r.interruptClose()
    if(!r.updatingActive){r.updateClockSettled=false;updateClockTimer.restart()}
    r.updatingActive=true
    r.updateRatio=Math.max(0,Math.min(1,Number(info.progress||0)))
    r.updateVersion=String(info.version||"")
    r.updateStage=String(info.stage||"download")
    r.open=true;dismiss.stop()
   }else{
    r.updatingActive=false;r.updateClockSettled=false
    if(!over.hovered&&!r.ringing&&!r.stormMessage&&!r.spotlight)r.collapse()
   }
  }
  function onUnlocked(){r.toast("Sessão desbloqueada")}
  function onUpdated(v){
   if(!r.discordCallAlerts)v.call=false
   if(v.call && !r.s.call && incoming.call)incoming.clear()
   if((v.microphone&&!r.s.microphone)||(v.camera&&!r.s.camera))privacyTimer.restart()
   r.checkHeat(v)
   if(v.call&&!r.s.call){r.since=Date.now();r.now=r.since}
   if(r.ready&&v.phones!==r.s.phones)r.toast(v.phones?"Fone conectado · "+v.phones:"Fone desconectado")
   if(r.ready&&v.mute!==r.s.mute)r.toast(v.mute?"Som silenciado":"Som ativado")
   const trackChanged = v.media.playing && (!r.s.media.playing || v.media.title!==r.s.media.title)
   if(trackChanged)r.manualTools=(r.focusMode==="dot")
   if(v.media && v.media.title!==r.s.media.title){r.miniShowArtist=false;r.miniMediaX=0;r.miniMediaY=0;r.miniMediaOpacity=1}
    if (!r.spotlight && !(r.utilityActive && r.open) && (r.focusMode!=="dot") && trackChanged) r.startMusicIntro()
   else if (!r.spotlight && ((v.low&&!r.s.low) || (v.screen&&!r.s.screen))) r.reveal()
   if(!seekTrackWrap.dragging)r.playhead=Math.max(0,v.media.position||0)
   r.s=v;r.ready=true
   if(r.deviceIndex >= r.deviceList.length){r.deviceIndex=0}
   if(!deviceSwapAnim.running && r.activeDevice){r.displayedCharge=Number(r.activeDevice.battery ?? 100)}
  }
 }
 component Note: Text{color:"#e9eaf0";font.pixelSize:13;elide:Text.ElideRight;textFormat:Text.PlainText}
 component RoundedArt: Item {
  id: artBox
  property string source: ""
  property real radius: 10
  property size sourceSize: Qt.size(168, 168)
  Image {
   id: rawArt
   anchors.fill: parent
   source: artBox.source
   sourceSize: artBox.sourceSize
   fillMode: Image.PreserveAspectCrop
   smooth: true
   mipmap: true
   visible: false
  }
  Rectangle {
   id: artMask
   anchors.fill: parent
   radius: artBox.radius
   color: "white"
   visible: false
   layer.enabled: true
  }
  MultiEffect {
   anchors.fill: parent
   source: rawArt
   maskEnabled: true
   maskSource: artMask
   maskThresholdMin: 0.5
   maskSpreadAtMin: 1.0
  }
 }
 component IslandTip: ToolTip {
  id: tipRoot
  delay: 260
  timeout: 3500
  topPadding: 5
  bottomPadding: 5
  leftPadding: 10
  rightPadding: 10
  enter: Transition {
   ParallelAnimation {
    NumberAnimation { property: "opacity"; from: 0; to: 1; duration: 140; easing.type: Easing.OutCubic }
    NumberAnimation { property: "scale"; from: 0.92; to: 1.0; duration: 140; easing.type: Easing.OutCubic }
   }
  }
  exit: Transition {
   NumberAnimation { property: "opacity"; to: 0; duration: 100; easing.type: Easing.InCubic }
  }
  contentItem: Text {
   text: tipRoot.text
   color: "#f2f4fa"
   font.pixelSize: 11
   font.bold: true
   textFormat: Text.PlainText
  }
  background: Rectangle {
   radius: 9
   color: "#f2141720"
   border.width: 1
   border.color: Qt.rgba(r.accent.r, r.accent.g, r.accent.b, 0.42)
  }
 }
 component Transport: Button {
  id:t
  required property string symbol
  required property string command
  required property string label
  property bool primary: false
  Layout.fillWidth:true
  implicitHeight:38
   enabled: {
    const controls = r.s.media.phoneControls
    const key = ({Next:"next",Previous:"previous",PlayPause:"playPause",loop:"repeat"})[command]
    return !controls || !key || !!controls[key]
   }
   opacity:enabled?1:0.4
  hoverEnabled:true
  Accessible.name:label
  IslandTip { visible: t.hovered; text: t.label }
  contentItem:Item { K.Icon {anchors.centerIn:parent;width:21;height:21;source:t.symbol;isMask:true;color:t.primary?"#21152e":"#e4dcee"} }
  background:Rectangle{radius:18;color:t.primary?(t.down?"#a988cc":r.accent):(t.hovered?"#38303e":"#25232b")}
  onClicked:islandBridge.act(command,r.s.media.service||"")
 }
 component Key: Button {
  id:k; property string commandName:""
  implicitHeight:34;hoverEnabled:true; Layout.fillWidth:true
  contentItem: Text {text:k.text;color:"white";font.pixelSize:13;horizontalAlignment:Text.AlignHCenter;verticalAlignment:Text.AlignVCenter}
  background: Rectangle {radius:14;color:k.down?"#485064":k.hovered?"#353846":"#202127"}
  onClicked:islandBridge.act(commandName,r.s.media.service||"")
 }
 component GhostButton: ToolButton {
  id: gb
  property string tip: ""
  implicitWidth: 30
  implicitHeight: 30
  hoverEnabled: true
  IslandTip {
   visible: gb.hovered && (gb.tip !== "" || gb.Accessible.name !== "")
   text: gb.tip !== "" ? gb.tip : gb.Accessible.name
  }
  background: Rectangle {
   radius: width / 2
   color: gb.down ? Qt.rgba(1, 1, 1, 0.18) : gb.hovered ? Qt.rgba(1, 1, 1, 0.10) : "transparent"
  }
 }
 Rectangle{
  y:7;width:parent.width;height:parent.height-7;radius:Math.min(height/2,20);clip:true
  gradient:Gradient {
   orientation:Gradient.Horizontal
   GradientStop{id:leftStop;position:0;color:r.closePhase>=2?"black":r.baseLeft;Behavior on color{ColorAnimation{duration:240}}}
   GradientStop{position:0.5;color:r.closePhase>=2?"black":r.privacyOnly?"#17382f":r.teamSkin?"#1a1b22":r.musicSkin?r.shade(r.coverInk,0.39):r.baseRight;Behavior on color{ColorAnimation{duration:240}}}
   GradientStop{id:rightStop;position:1;color:r.closePhase>=2?"black":r.baseRight;Behavior on color{ColorAnimation{duration:240}}}
  }
  border.width:r.open?1:0;border.color:Qt.rgba(r.accent.r,r.accent.g,r.accent.b,.32)
   HoverHandler{id:over;onHoveredChanged:{if(hovered){if(r.closePhase)r.interruptClose();if(r.musicIntro){r.musicIntro=false;musicIntroTimer.stop();r.manualTools=false}else if(!r.open)r.manualTools=(r.focusMode==="jogos"&&r.gamingActive)?true:!r.media;r.open=true;dismiss.stop()}else if(r.controlsHeader && r.spotlight?.pregame){moment.restart()}else if(r.open&&!r.launcherMode&&!r.ringing&&!r.stormMessage&&!r.spotlight&&!r.updatingActive&&!(r.utilityActive&&r.utilityPage===2)){dismiss.stop();r.collapse()}}}
  TapHandler {enabled:!r.open;onTapped:r.open=true;onLongPressed:r.open=true}
  Rectangle {
   anchors.centerIn:parent;width:20;height:20;radius:10
   visible:r.closePhase===3;opacity:r.glow;rotation:r.orbit
   gradient:Gradient {orientation:Gradient.Horizontal
    GradientStop{position:0;color:r.closingLeft}
    GradientStop{position:1;color:r.closingRight}
   }
  }
  Item {anchors.fill:parent;opacity:r.contentAlpha;enabled:r.closePhase===0
  Row {
   anchors.centerIn:parent; spacing:6; visible:r.miniFinal && r.closePhase===0
   VectorIcon {anchors.verticalCenter:parent.verticalCenter;width:18;height:18;name:"trophy"}
   Text {anchors.verticalCenter:parent.verticalCenter;text:r.finalSeconds?r.countdownText(r.finalSeconds):"Atraso"
    font.family:"monospace";font.pixelSize:13;font.bold:true;color:"#f5e5bd"}
  }
  Row {
   anchors.centerIn:parent;spacing:7
   visible:r.miniWeather && !r.open && !!r.spotlight?.weather
   opacity:Math.max(0,1-r.unfold*2)
   WeatherIcon {anchors.verticalCenter:parent.verticalCenter;width:22;height:22;iconName:r.spotlight?.weather?.icon||"cloud"}
   Note {anchors.verticalCenter:parent.verticalCenter;text:(r.spotlight?.weather?.temp??"")+" °C";font.bold:true}
  }
  RowLayout {
   visible: !r.miniFinal && !r.miniWeather && !r.open && r.showGamingPill
   anchors.fill: parent
   anchors.leftMargin: 12
   anchors.rightMargin: 10
   spacing: 8
   Rectangle {
    width: 7
    height: 7
    radius: 4
    color: "#8ff0bb"
    SequentialAnimation on opacity {
     running: !r.open && r.showGamingPill
     loops: Animation.Infinite
     NumberAnimation { from: 1.0; to: 0.35; duration: 900; easing.type: Easing.InOutSine }
     NumberAnimation { from: 0.35; to: 1.0; duration: 900; easing.type: Easing.InOutSine }
    }
   }
   Row {
    spacing: 7
    Layout.fillWidth: true
    Text { text: "CPU " + (r.gamingData?.cpu ?? 0) + "%"; color: (r.gamingData?.cpu ?? 0) >= 85 ? "#ff7b7b" : "#8ff0bb"; font.pixelSize: 12; font.bold: true }
    Text { text: "·"; color: "#5f677a"; font.pixelSize: 12; font.bold: true }
    Text { text: "GPU " + (r.gamingData?.gpu ?? 0) + "%"; color: (r.gamingData?.gpu ?? 0) >= 85 ? "#ff7b7b" : "#9bd7ff"; font.pixelSize: 12; font.bold: true }
   }
   Rectangle {
    implicitWidth: 68
    implicitHeight: 22
    radius: 8
    color: r.gamingShowFps ? "#252015" : "#211c2b"
    border.width: 1
    border.color: r.gamingShowFps ? "#4c3d19" : "#3a2f52"
    clip: true
    Text {
     anchors.horizontalCenter: parent.horizontalCenter
     y: (parent.height - height) / 2 + r.gamingMetricY
     opacity: r.gamingMetricOpacity
     text: r.gamingShowFps ? ((r.gamingData?.fps ?? 0) > 0 ? (r.gamingData.fps + " FPS") : ((r.gamingData?.hz ?? 60) + " Hz")) : ("RAM " + (r.gamingData?.ram ?? 0) + "%")
     color: r.gamingShowFps ? "#ffcf70" : "#c1a0ff"
     font.pixelSize: 11
     font.bold: true
    }
   }
  }
  RowLayout{
    visible:(!r.dotOnly || r.privacyOnly) && !r.miniFinal && !r.miniWeather && !r.open && !r.showGamingPill && (!!r.summary||!!r.fadingText);opacity:r.privacyOpacity;anchors.fill:parent;anchors.leftMargin:12;anchors.rightMargin:12
   K.Icon {visible:r.micIndicator;source:"audio-input-microphone-symbolic";isMask:true;color:"#65e69e";Layout.preferredWidth:15;Layout.preferredHeight:15;Accessible.name:"Microfone em uso"}
   K.Icon {visible:r.cameraIndicator;source:"camera-web-symbolic";isMask:true;color:"#62e5d1";Layout.preferredWidth:15;Layout.preferredHeight:15;Accessible.name:"Câmera em uso"}
   RoundedArt {visible:!r.privacyOnly&&r.media&&!r.match&&!!source;width:24;height:24;Layout.preferredWidth:24;Layout.preferredHeight:24;radius:6;source:r.s.media.art||"";sourceSize:Qt.size(96,96)}
   RowLayout {
    visible:!r.privacyOnly&&!!r.match&&!r.notice;Layout.fillWidth:true;spacing:5
    Image {Layout.preferredWidth:18;Layout.preferredHeight:18;source:r.match?.home.logo||"";sourceSize:Qt.size(72,72);fillMode:Image.PreserveAspectFit;smooth:true;mipmap:true}
    Note {Layout.fillWidth:true;Layout.minimumWidth:0;Layout.preferredWidth:48;text:r.match?.home.name||""}
    Note {font.bold:true;text:r.match?r.match.home.goals+" : "+r.match.away.goals:""}
    Note {Layout.fillWidth:true;Layout.minimumWidth:0;Layout.preferredWidth:48;horizontalAlignment:Text.AlignRight;text:r.match?.away.name||""}
    Image {Layout.preferredWidth:18;Layout.preferredHeight:18;source:r.match?.away.logo||"";sourceSize:Qt.size(72,72);fillMode:Image.PreserveAspectFit;smooth:true;mipmap:true}
    Note {font.pixelSize:11;color:"#bfc6ce";text:r.matchClock}
   }
   Item {
    id: miniTextBox
    visible: r.privacyOnly || !r.match || !!r.notice
    Layout.fillWidth: true
    Layout.minimumWidth: 0
    implicitHeight: miniSummaryNote.implicitHeight
    clip: true
    Note {
     id: miniSummaryNote
     width: r.miniMediaActive ? Math.max(parent.width, implicitWidth) : parent.width
     elide: r.miniMediaActive ? Text.ElideNone : Text.ElideRight
     horizontalAlignment: (r.miniMediaActive && !r.miniNeedsScroll) ? Text.AlignHCenter : Text.AlignLeft
     x: r.miniMediaActive ? (r.miniNeedsScroll ? r.miniMediaX : 0) : 0
     y: r.miniMediaActive ? r.miniMediaY : 0
     opacity: r.miniMediaActive ? r.miniMediaOpacity : 1
     color: r.miniMediaActive && r.miniShowArtist ? "#c8cedb" : "#e9eaf0"
     text: r.fadingText || (r.miniMediaActive && r.miniShowArtist ? r.s.media.artist : r.summary)
    }
   }
   GhostButton {
    visible: !r.privacyOnly && r.media && !r.match
    Accessible.name: r.s.media.playing ? "Pausar" : "Continuar"
    contentItem: VectorIcon {
     name: r.s.media.playing ? "pause" : "play"
     width: 18
     height: 18
    }
    onClicked: islandBridge.act("PlayPause", r.s.media.service)
   }
   Row{spacing:2;visible:!r.privacyOnly&&!r.match&&(r.s.media.playing===true||r.s.call===true)
    Repeater{model:4;Rectangle{required property int index;anchors.verticalCenter:parent.verticalCenter;width:3;height:5;radius:2;color:r.accent;SequentialAnimation on height{running:r.s.media.playing===true||r.s.call===true;loops:Animation.Infinite;NumberAnimation{to:7+index*2;duration:180+index*50}NumberAnimation{to:3;duration:230+index*30}}}}
   }
  }
  Substitution {x:14;y:14;width:parent.width-28;height:127
   person:r.spotlight?.substitution;demo:!!r.spotlight?.demo
   visible:!!person && !r.ringing && !r.stormMessage && r.unfold>0.3}
  RowLayout {
   x:24;y:14;width:parent.width-48;height:74;spacing:12
   visible:!!r.spotlight?.weather&&!r.stormMessage&&!r.ringing&&r.unfold>0.3
   WeatherIcon {width:42;height:42;iconName:r.spotlight?.weather?.icon||"cloud"}
   ColumnLayout {Layout.fillWidth:true;spacing:2
    Note{text:"Campinas";color:"#bcc6d6";font.pixelSize:11}
    Note{text:r.spotlight?.weather?.label||"";font.bold:true}
   }
   Note{text:(r.spotlight?.weather?.temp??"")+" °C";font.pixelSize:29;font.bold:true}
  }
  GhostButton {
   x:12;y:6;z:3;width:32;height:30
   visible:r.open && !!r.pregame && !r.stormMessage && !r.ringing && r.unfold>0.7
   contentItem: Text {
    text: r.pregameControls ? "‹" : "›"
    color: "#e4dcee"
    font.pixelSize: 18
    horizontalAlignment: Text.AlignHCenter
    verticalAlignment: Text.AlignVCenter
   }
   Accessible.name:r.pregameControls?"Voltar ao pré-jogo":"Mostrar controles"
   onClicked:{
    r.pregameControls=!r.pregameControls
    if(r.pregameControls)r.manualTools=true
    if(r.spotlight?.pregame){if(r.pregameControls)moment.stop();else moment.restart()}
   }
  }
  Pregame {
   x:14;y:14;width:parent.width-28;height:112;game:r.pregameControls?null:r.pregame
   visible:!!game && !r.ringing && !r.stormMessage && r.unfold>0.3
  }
  CardReview {x:14;y:14;width:parent.width-28;height:127;review:r.spotlight?.review?.original?r.spotlight.review:null
   visible:!!review && !r.ringing && !r.stormMessage && r.unfold>0.3}
  GoalReview {x:14;y:14;width:parent.width-28;height:127;review:r.spotlight?.review?.original?null:r.spotlight?.review
   visible:!!review && !r.ringing && !r.stormMessage && r.unfold>0.3}
  Thermal {
   x:14;y:14;width:parent.width-28;height:127
   chip:r.spotlight?.thermal||""; demo:!!r.spotlight?.reading;sample:r.spotlight?.reading||r.s.thermal?.[chip]
   visible:!!chip && !r.ringing && !r.stormMessage && r.unfold>0.3
  }
  Booking {x:14;y:14;width:parent.width-28;height:127;booking:r.spotlight?.booking;demo:!!r.spotlight?.demo
   visible:!!booking && !r.ringing && !r.stormMessage && r.unfold>0.3}
  ColumnLayout {
   id: launcherPane
   x: 14
   y: 14 + r.launcherAnimY
   width: parent.width - 28
   spacing: 8
   visible: r.launcherMode && !r.stormMessage && r.unfold > 0.3
   opacity: r.launcherAnimOpacity
   Rectangle {
    Layout.fillWidth: true
    implicitHeight: 38
    radius: 12
    color: "#1b1d28"
    border.width: 1
    border.color: launcherInput.activeFocus ? r.accent : "#2f3344"
    RowLayout {
     anchors.fill: parent
     anchors.leftMargin: 12
     anchors.rightMargin: 10
     spacing: 8
     Text { text: "⌘"; color: r.accent; font.pixelSize: 15; font.bold: true }
     TextField {
      id: launcherInput
      Layout.fillWidth: true
      text: r.launcherQuery
      onTextChanged: { r.launcherQuery = text; r.launcherIndex = 0; fileSearchTimer.restart() }
      placeholderText: "Apps, locais, arquivos ou pergunte algo..."
      placeholderTextColor: "#7e869b"
      color: "white"
      font.pixelSize: 14
      background: Item {}
      selectByMouse: true
      Keys.onDownPressed: r.launcherIndex = Math.min(Math.max(0, r.launcherItems.length - 1), r.launcherIndex + 1)
      Keys.onUpPressed: r.launcherIndex = Math.max(0, r.launcherIndex - 1)
      Keys.onReturnPressed: r.launchSelectedApp(r.launcherIndex)
      Keys.onEnterPressed: r.launchSelectedApp(r.launcherIndex)
      Keys.onEscapePressed: r.closeLauncher(true)
     }
     Rectangle {
      implicitWidth: 34
      implicitHeight: 20
      radius: 6
      color: "#262938"
      Text { anchors.centerIn: parent; text: "ESC"; color: "#9ba3b8"; font.pixelSize: 9; font.bold: true }
      MouseArea { anchors.fill: parent; cursorShape: Qt.PointingHandCursor; onClicked: r.closeLauncher(true) }
     }
    }
   }
   Item {
    Layout.fillWidth: true
    implicitHeight: r.launcherItems.length ? (r.launcherItems.length * 46) : 34
    Behavior on implicitHeight { NumberAnimation { duration: 150; easing.type: Easing.OutCubic } }
    Note {
     visible: !r.launcherItems.length
     anchors.centerIn: parent
     text: "Nenhum resultado encontrado"
     color: "#8f96ab"
    }
    Rectangle {
     visible: r.launcherItems.length > 0
     width: parent.width
     height: 42
     radius: 10
     y: r.launcherIndex * 46
     color: "#262a3a"
     border.width: 1
     border.color: "#394058"
     Behavior on y { NumberAnimation { duration: 130; easing.type: Easing.OutCubic } }
    }
    Column {
     width: parent.width
     spacing: 4
     Repeater {
      model: r.launcherItems
      delegate: Item {
       required property var modelData
       required property int index
       width: parent.width
       height: 42
       RowLayout {
        anchors.fill: parent
        anchors.leftMargin: 10
        anchors.rightMargin: 10
        spacing: 10
        Item {
         Layout.preferredWidth: 24
         Layout.preferredHeight: 24
         Image {
          anchors.fill: parent
          visible: modelData.kind === "app" && !!(modelData.icon)
          source: modelData.icon || ""
          sourceSize: Qt.size(64, 64)
          fillMode: Image.PreserveAspectFit
          smooth: true
          mipmap: true
         }
         Rectangle {
          anchors.fill: parent
          radius: 6
          color: modelData.kind === "action" ? "#273348" : modelData.kind === "file" ? "#2b2f3d" : "#2e3346"
          visible: modelData.kind !== "app" || !(modelData.icon)
          Text {
           anchors.centerIn: parent
           text: modelData.kind === "file" ? "📄" : (modelData.iconText || (modelData.name || "?").slice(0, 1).toUpperCase())
           color: "#d4d8e4"
           font.pixelSize: 12
           font.bold: true
          }
         }
        }
        ColumnLayout {
         Layout.fillWidth: true
         spacing: 0
         Note {
          Layout.fillWidth: true
          text: modelData.name || ""
          font.bold: index === r.launcherIndex
          color: index === r.launcherIndex ? "white" : "#d0d5e2"
         }
         Note {
          visible: !!(modelData.subtitle || (modelData.kind === "file" && modelData.folder))
          Layout.fillWidth: true
          text: modelData.subtitle || modelData.folder || ""
          color: "#858da3"
          font.pixelSize: 10
         }
        }
        Rectangle {
         visible: index !== r.launcherIndex && (modelData.kind === "file" || modelData.kind === "action")
         implicitWidth: badgeTxt.implicitWidth + 10
         implicitHeight: 18
         radius: 5
         color: "#222534"
         Text {
          id: badgeTxt
          anchors.centerIn: parent
          text: modelData.kind === "file" ? "ARQUIVO" : (modelData.badge || "AÇÃO")
          color: "#8f98b2"
          font.pixelSize: 9
          font.bold: true
         }
        }
        Text {
         visible: index === r.launcherIndex
         text: modelData.copyText ? "Copiar ↵" : "Abrir ↵"
         color: r.accent
         font.pixelSize: 11
         font.bold: true
        }
       }
       MouseArea {
        anchors.fill: parent
        hoverEnabled: true
        cursorShape: Qt.PointingHandCursor
        onEntered: r.launcherIndex = index
        onClicked: r.launchSelectedApp(index)
       }
      }
     }
    }
   }
  }
  Item {
   id: musicIntroCard
   x: 14
   y: 14
   width: parent.width - 28
   height: 104
   visible: r.musicIntro && !r.ringing && !r.stormMessage && !r.updatingActive && r.unfold > 0.3
   RoundedArt {
    id: introArt
    x: r.introCoverX
    anchors.verticalCenter: parent.verticalCenter
    width: 82
    height: 82
    radius: 14
    source: r.s.media.art || ""
    sourceSize: Qt.size(246, 246)
    scale: r.introCoverScale
    opacity: r.introCoverOpacity
   }
   ColumnLayout {
    x: 96 + r.introTextX
    width: parent.width - 96
    anchors.verticalCenter: parent.verticalCenter
    spacing: 3
    opacity: r.introTextOpacity
    Note {
     Layout.fillWidth: true
     horizontalAlignment: Text.AlignHCenter
     text: "TOCANDO AGORA"
     color: r.accent
     font.pixelSize: 10
     font.bold: true
     font.letterSpacing: 1.3
    }
    Item {
     id: introSpotTitleWrap
     Layout.fillWidth: true
     implicitHeight: introSpotTitle.implicitHeight
     clip: true
     Note {
      id: introSpotTitle
      property real scrollX: 0
      readonly property real overflow: Math.max(0, implicitWidth - introSpotTitleWrap.width)
      x: scrollX
      width: Math.max(introSpotTitleWrap.width, implicitWidth)
      horizontalAlignment: overflow > 2 ? Text.AlignLeft : Text.AlignHCenter
      elide: Text.ElideNone
      font.bold: true
      font.pixelSize: 16
      color: "white"
      text: r.s.media.title || ""
      SequentialAnimation on scrollX {
       running: r.musicIntro && r.open && introSpotTitle.overflow > 2
       loops: 1
       PauseAnimation { duration: 650 }
       NumberAnimation { to: -introSpotTitle.overflow; duration: Math.max(1000, Math.round(introSpotTitle.overflow * 22)); easing.type: Easing.InOutSine }
       ScriptAction { script: if (r.musicIntro) introMetaAnim.restart() }
      }
      onTextChanged: scrollX = 0
     }
    }
    ColumnLayout {
     Layout.fillWidth: true
     spacing: 2
     opacity: r.introMetaOpacity
     transform: Translate { y: r.introMetaY }
     Note {
      Layout.fillWidth: true
      horizontalAlignment: Text.AlignHCenter
      elide: Text.ElideRight
      color: "#d4d8e4"
      font.pixelSize: 13
      text: r.s.media.artist || ""
     }
     Item {
      id: introSpotAlbumWrap
      visible: !!(r.s.media.album)
      Layout.fillWidth: true
      implicitHeight: introSpotAlbum.implicitHeight
      clip: true
      Note {
       id: introSpotAlbum
       property real scrollX: 0
       readonly property real overflow: Math.max(0, implicitWidth - introSpotAlbumWrap.width)
       x: scrollX
       width: Math.max(introSpotAlbumWrap.width, implicitWidth)
       horizontalAlignment: overflow > 2 ? Text.AlignLeft : Text.AlignHCenter
       elide: Text.ElideNone
       color: "#98a0b5"
       font.pixelSize: 11
       text: r.s.media.album || ""
       SequentialAnimation on scrollX {
        running: r.musicIntro && r.open && r.introMetaOpacity > 0.5 && introSpotAlbum.overflow > 2
        loops: 1
        PauseAnimation { duration: 500 }
        NumberAnimation { to: -introSpotAlbum.overflow; duration: Math.max(900, Math.round(introSpotAlbum.overflow * 20)); easing.type: Easing.InOutSine }
       }
       onTextChanged: scrollX = 0
      }
     }
    }
   }
  }
  Goal {x:14;y:14;width:parent.width-28;height:127
   game:r.spotlight?.goal?r.spotlight:null
   visible:!!game && !r.ringing && !r.stormMessage && r.unfold>0.3}
  Draw {
   id:draw; x:14; y:14; width:parent.width-28; height:implicitHeight
   visible:!r.betweenCards && r.drawn && !r.ringing && !r.stormMessage && r.unfold>0.3
   game:r.drawn?r.spotlight:null; rows:r.rankings; phase:r.drawn?r.victoryPhase:0; scoreReveal:r.scoreReveal
  }
  Victory{id:victory;resetting:r.betweenCards;opacity:r.betweenCards?0:1;gold:r.victoryGold;scoreReveal:r.scoreReveal;visible:r.celebrating && !r.ringing && !r.stormMessage && r.unfold>0.3;x:14;y:14;width:parent.width-28;height:implicitHeight;game:(r.spotlight?.thermal||r.spotlight?.weather)?null:r.spotlight;rows:r.rankings;phase:r.victoryPhase}
  DiscordRing {
   id:incoming; enabled:r.discordCallAlerts; x:18;y:14;width:parent.width-36;visible:r.ringing && r.open
   onCallChanged:{if(call){if(r.closePhase)r.interruptClose();r.open=true;dismiss.stop()}else if(!r.spotlight&&!r.stormMessage)dismiss.restart()}
   onOpenDiscord:islandBridge.act("discord","")
  }
  InmetCard {
   id:bulletin;x:18;y:14;width:parent.width-36
   visible:r.inmet && r.open;message:r.inmet?r.stormMessage:""
   onExpandedChanged:if(expanded)stormTimer.stop();else if(r.inmet)stormTimer.restart()
  }
  Item {
   id:updatingPane
   visible:r.updatingActive && r.unfold>0.25
   enabled:r.open && r.updatingActive
   opacity:Math.max(0,(r.unfold-0.25)/0.75)
   x:(parent.width-width)/2
   y:14+8*(1-r.unfold)
   width:364
   implicitHeight:56
   height:implicitHeight
   Rectangle {
    id:updateClockWrap
    width:44;height:44;radius:22;color:"#191d26";border.width:1;border.color:"#338ff0bb"
    anchors.verticalCenter:parent.verticalCenter
    x:r.updateClockSettled?4:(updatingPane.width-width)/2
    Behavior on x { NumberAnimation { duration: 420; easing.type: Easing.OutQuint } }
    VectorIcon {
     anchors.centerIn:parent
     width:24;height:24
     name:"clock"
    }
   }
   ColumnLayout {
    anchors.left:updateClockWrap.right
    anchors.leftMargin:14
    anchors.right:parent.right
    anchors.rightMargin:6
    anchors.verticalCenter:parent.verticalCenter
    spacing:7
    opacity:r.updateClockSettled?1:0
    Behavior on opacity { NumberAnimation { duration: 260; easing.type: Easing.OutCubic } }
    RowLayout {
     Layout.fillWidth:true
     Text {
      text:"Updating..."
      color:"white"
      font.pixelSize:15
      font.bold:true
      Layout.fillWidth:true
     }
     Note {
      text:(r.updateStage==="install"||r.updateStage==="done"?"Instalando ":"Baixando ")+Math.round(r.updateRatio*100)+"%"
      color:"#8ff0bb"
      font.pixelSize:11
      font.bold:true
     }
    }
    Rectangle {
     Layout.fillWidth:true
     implicitHeight:6
     radius:3
     color:"#2a2e3b"
     Rectangle {
      height:parent.height
      radius:3
      width:parent.width*Math.max(0.03,Math.min(1,r.updateRatio))
      Behavior on width { NumberAnimation { duration: 200; easing.type: Easing.OutCubic } }
      gradient:Gradient {
       orientation:Gradient.Horizontal
       GradientStop { position:0; color:"#8ff0bb" }
       GradientStop { position:1; color:"#c1a0ff" }
      }
     }
    }
   }
  }
   UtilityDeck {
    id:utilityDeck
    x:(parent.width-width)/2; y:14+8*(1-r.unfold); width:364
    visible:r.utilityActive && r.unfold>0.32; enabled:r.open && r.utilityActive
    opacity:Math.max(0,(r.unfold-0.32)/0.68)
    page:r.utilityPage || 1
    readings:r.utilityState; weather:r.utilityWeatherState
    devices:r.s.bluetoothDevices || []
    controller:islandUtilities
    onNavigate:function(page){r.utilityPage=page;dismiss.stop()}
    onCloseRequested:{r.utilityPage=0;if(!over.hovered)dismiss.restart()}
    onSettingsRequested:{islandBridge.act("config","")}
   }
   ColumnLayout{
    id:pane;visible:!r.utilityActive&&!r.launcherMode&&!r.musicIntro&&!r.updatingActive&&(!r.pregame||r.pregameControls||!!r.stormMessage)&&!r.ringing&&!r.inmet&&!r.betweenCards&&opacity>0&&(!(r.celebrating||r.drawn||r.spotlight?.review||r.spotlight?.weather||r.spotlight?.thermal||r.spotlight?.goal||r.spotlight?.substitution||r.spotlight?.booking)||!!r.stormMessage);enabled:r.open&&!r.utilityActive&&!r.musicIntro&&!r.launcherMode;opacity:(r.musicIntro||r.launcherMode)?0:Math.max(0,(r.unfold-0.32)/0.68);x:(parent.width-width)/2;y:14+(r.controlsHeader?30:0)+8*(1-r.unfold);width:364;spacing:9
   ColumnLayout{
    visible:!!r.stormMessage;Layout.fillWidth:true;spacing:6
    Note{text:r.stormMessage.startsWith("IDAP • ")?"DEFESA CIVIL":"ALERTA DE TEMPO";color:"#ff8b82";font.bold:true;font.letterSpacing:1.2}
    Text{text:r.stormMessage;textFormat:Text.PlainText;Layout.fillWidth:true;color:"white";font.pixelSize:18;wrapMode:Text.WordWrap}
    Note{text:r.stormMessage.startsWith("IDAP • ")?"Defesa Civil • IDAP":r.stormMessage.startsWith("INMET • ")?"INMET via RadarMeteorológico":"Open-Meteo";color:"#bbc0c8"}
   }
   RowLayout {
    Layout.fillWidth:true;spacing:12
    Rectangle {
     visible:!r.playerView
     width:42;height:42;radius:21;color:"#191d23"
     Canvas { id:ring;anchors.fill:parent;property real charge:r.displayedCharge;onChargeChanged:requestPaint();property color ink:r.accent;onInkChanged:requestPaint()
      onPaint:{let c=getContext("2d");c.reset();c.lineWidth=3;c.strokeStyle="#383a42";c.beginPath();c.arc(21,21,17,0,Math.PI*2);c.stroke();c.strokeStyle=ink;c.beginPath();c.arc(21,21,17,-Math.PI/2,-Math.PI/2+Math.PI*2*Math.max(0,Math.min(100,charge))/100);c.stroke()}
     }
     Note{anchors.centerIn:parent;text:Math.round(r.displayedCharge)+"";font.bold:true}
    }
    ColumnLayout{Layout.fillWidth:true;spacing:2
     Note{Layout.fillWidth:true;color:r.accent;font.pixelSize:11;text:(r.s.call?"DISCORD":r.playerView?("MÍDIA"+(r.s.media.service?" · "+r.playerName(r.s.media.service):"")):r.gamingActive?"MODO GAMING":(r.activeDevice?.kind==="bt"?"BLUETOOTH":"ABACATÃO"))+(typeof islandVersion==="string"&&islandVersion?"  ·  v"+islandVersion:"");font.letterSpacing:1.3}
     Item {
      Layout.fillWidth: true
      implicitHeight: headerTitle.implicitHeight
      clip: true
      Note {
       id: headerTitle
       width: parent.width
       y: r.playerView ? 0 : r.deviceTextY
       opacity: r.playerView ? 1 : r.deviceTextOpacity
       font.pixelSize: 17
       font.bold: true
       text: r.notice || (r.s.call ? "Microfone ativo" : r.playerView ? (r.s.media.playing ? "Tocando agora" : "Reprodução pausada") : r.gamingActive ? (r.gamingData.game + " · Em jogo") : r.s.low ? "Bateria fraca" : r.s.mute ? "Som silenciado" : (r.activeDevice?.kind === "bt" ? r.activeDevice.name : "Controles rápidos"))
      }
     }
    }
    GhostButton {
      visible:!r.spotlight&&!r.stormMessage
      Accessible.name: "Central de utilidades"
      contentItem: Item {
       Grid { anchors.centerIn:parent; columns:2; spacing:3
        Repeater { model:4; Rectangle { width:6;height:6;radius:2;color:r.accent } }
       }
      }
      onClicked: {r.utilityPage=1;dismiss.stop()}
     }
     GhostButton {
     Accessible.name: "Abrir lançador de apps"
     contentItem: Text {
      text: "⌘"
      color: "#e4dcee"
      font.pixelSize: 15
      horizontalAlignment: Text.AlignHCenter
      verticalAlignment: Text.AlignVCenter
     }
     onClicked: r.openLauncher("")
    }
    GhostButton {
     visible: r.media && !r.playerView
     Accessible.name: "Abrir player"
     contentItem: VectorIcon {
      name: "music-note"
      width: 18
      height: 18
     }
     onClicked: { r.manualTools = false; musicReturnTimer.restart() }
    }
    GhostButton {
     visible: r.playerView
     Accessible.name: "Voltar aos controles"
     contentItem: Text {
      text: "‹"
      color: "#e4dcee"
      font.pixelSize: 18
      horizontalAlignment: Text.AlignHCenter
      verticalAlignment: Text.AlignVCenter
     }
     onClicked: r.manualTools = true
    }
    GhostButton {
     Accessible.name: "Recolher ilha"
     contentItem: Text {
      text: "×"
      color: "#e4dcee"
      font.pixelSize: 18
      horizontalAlignment: Text.AlignHCenter
      verticalAlignment: Text.AlignVCenter
     }
     onClicked: r.open = false
    }
   }
   Note{visible:!r.playerView&&(!!r.s.phones||r.s.audio===true||r.s.screen===true);Layout.fillWidth:true;text:[r.s.phones,r.s.audio?"Microfone ativo":"",r.s.screen?"Captura de tela":""].filter(Boolean).join("  ·  ")}
   Rectangle {
    visible: !!r.availableUpdate && !r.updatingActive
    Layout.fillWidth: true
    implicitHeight: 38
    radius: 12
    color: "#1a2320"
    border.width: 1
    border.color: "#448ff0bb"
    RowLayout {
     anchors.fill: parent
     anchors.leftMargin: 10
     anchors.rightMargin: 8
     spacing: 8
     VectorIcon { width: 16; height: 16; name: "clock" }
     Note {
      Layout.fillWidth: true
      text: "Nova versão v" + r.availableUpdate
      color: "#8ff0bb"
      font.bold: true
      font.pixelSize: 12
     }
     Button {
      id: updateNowBtn
      implicitHeight: 26
      hoverEnabled: true
      focusPolicy: Qt.NoFocus
      contentItem: Text {
       text: "Atualizar"
       color: "#11131a"
       font.pixelSize: 12
       font.bold: true
       horizontalAlignment: Text.AlignHCenter
       verticalAlignment: Text.AlignVCenter
       leftPadding: 10
       rightPadding: 10
      }
      background: Rectangle {
       radius: 13
       color: updateNowBtn.down ? "#6bd19a" : updateNowBtn.hovered ? "#a4f5c8" : "#8ff0bb"
      }
      onClicked: {
       r.availableUpdate = ""
       islandBridge.act("apply_update", "")
      }
     }
    }
   }
   RowLayout{
    visible:r.playerView
    spacing:12
    RoundedArt{visible:!!source;Layout.preferredWidth:58;Layout.preferredHeight:58;radius:10;source:r.s.media.art||"";sourceSize:Qt.size(174,174)}
    ColumnLayout{
     Layout.fillWidth:true
     spacing:2
     Item {
      id: expTitleWrap
      Layout.fillWidth: true
      implicitHeight: expTitleTxt.implicitHeight
      clip: true
      Note {
       id: expTitleTxt
       property real scrollX: 0
       readonly property real overflow: Math.max(0, implicitWidth - expTitleWrap.width)
       x: scrollX
       width: Math.max(expTitleWrap.width, implicitWidth)
       elide: Text.ElideNone
       font.bold: true
       font.pixelSize: 14
       text: r.s.media.title || ""
       SequentialAnimation on scrollX {
        running: r.open && r.playerView && expTitleTxt.overflow > 2
        loops: Animation.Infinite
        PauseAnimation { duration: 1100 }
        NumberAnimation { to: -expTitleTxt.overflow; duration: Math.max(1200, Math.round(expTitleTxt.overflow * 24)); easing.type: Easing.InOutSine }
        PauseAnimation { duration: 900 }
        NumberAnimation { to: 0; duration: 450; easing.type: Easing.OutCubic }
       }
       onTextChanged: scrollX = 0
      }
     }
     Item {
      id: expArtistWrap
      Layout.fillWidth: true
      implicitHeight: expArtistTxt.implicitHeight
      clip: true
      Note {
       id: expArtistTxt
       property real scrollX: 0
       readonly property real overflow: Math.max(0, implicitWidth - expArtistWrap.width)
       x: scrollX
       width: Math.max(expArtistWrap.width, implicitWidth)
       elide: Text.ElideNone
       color: "#d4d8e4"
       font.pixelSize: 12
       text: r.s.media.artist || ""
       SequentialAnimation on scrollX {
        running: r.open && r.playerView && expArtistTxt.overflow > 2
        loops: Animation.Infinite
        PauseAnimation { duration: 1100 }
        NumberAnimation { to: -expArtistTxt.overflow; duration: Math.max(1200, Math.round(expArtistTxt.overflow * 24)); easing.type: Easing.InOutSine }
        PauseAnimation { duration: 900 }
        NumberAnimation { to: 0; duration: 450; easing.type: Easing.OutCubic }
       }
       onTextChanged: scrollX = 0
      }
     }
     Item {
      id: expAlbumWrap
      visible: !!(r.s.media.album)
      Layout.fillWidth: true
      implicitHeight: expAlbumTxt.implicitHeight
      clip: true
      Note {
       id: expAlbumTxt
       property real scrollX: 0
       readonly property real overflow: Math.max(0, implicitWidth - expAlbumWrap.width)
       x: scrollX
       width: Math.max(expAlbumWrap.width, implicitWidth)
       elide: Text.ElideNone
       color: "#98a0b5"
       font.pixelSize: 11
       text: r.s.media.album || ""
       SequentialAnimation on scrollX {
        running: r.open && r.playerView && expAlbumTxt.overflow > 2
        loops: Animation.Infinite
        PauseAnimation { duration: 1100 }
        NumberAnimation { to: -expAlbumTxt.overflow; duration: Math.max(1200, Math.round(expAlbumTxt.overflow * 24)); easing.type: Easing.InOutSine }
        PauseAnimation { duration: 900 }
        NumberAnimation { to: 0; duration: 450; easing.type: Easing.OutCubic }
       }
       onTextChanged: scrollX = 0
      }
     }
    }
    TapHandler{onTapped:islandBridge.act("open_player",r.s.media.service||"")}
   }
   Note {visible:r.playerView && r.liveMedia;text:"●  AO VIVO";color:"#ff8787";font.bold:true;font.pixelSize:11}
   RowLayout{
    visible:r.playerView && !r.liveMedia && r.s.media.position>=0 && r.s.media.length>0;Layout.fillWidth:true
    Note{text:r.stamp(r.playhead);font.pixelSize:11}
    Item {
     id: seekTrackWrap
     Layout.fillWidth: true
     implicitHeight: 16
     property bool dragging: false
     readonly property real ratio: Math.max(0, Math.min(1, r.playhead / (r.s.media.length || 1)))
     Rectangle {
      id: seekTrack
      anchors.verticalCenter: parent.verticalCenter
      width: parent.width
      height: seekMouse.containsMouse || seekTrackWrap.dragging ? 7 : 5
      Behavior on height { NumberAnimation { duration: 120 } }
      radius: height / 2
      color: "#413e46"
      Rectangle {
       height: parent.height
       radius: height / 2
       width: parent.width * seekTrackWrap.ratio
       color: r.accent
      }
     }
     Rectangle {
      width: 12; height: 12; radius: 6
      color: "white"
      border.width: 2; border.color: r.accent
      anchors.verticalCenter: parent.verticalCenter
      x: Math.max(0, Math.min(parent.width - width, parent.width * seekTrackWrap.ratio - width / 2))
      visible: seekMouse.containsMouse || seekTrackWrap.dragging
     }
     MouseArea {
      id: seekMouse
      anchors.fill: parent
      enabled: !r.s.media.phoneControls || !!r.s.media.phoneControls.seek
      hoverEnabled: true
      cursorShape: Qt.PointingHandCursor
      function updateFromX(mx) {
       const ratio = Math.max(0, Math.min(1, mx / Math.max(1, width)))
       r.playhead = ratio * (r.s.media.length || 0)
       return r.playhead
      }
      onPressed: mouse => {
       seekTrackWrap.dragging = true
       updateFromX(mouse.x)
      }
      onPositionChanged: mouse => {
       if (seekTrackWrap.dragging) updateFromX(mouse.x)
      }
      onReleased: mouse => {
       const target = updateFromX(mouse.x)
       seekTrackWrap.dragging = false
       islandBridge.seek(target, r.s.media.service || "")
      }
     }
    }
    Note{text:"−"+r.stamp((r.s.media.length||0)-r.playhead);font.pixelSize:11}
   }
   RowLayout{visible:r.playerView;spacing:8
    Transport{symbol:"media-skip-backward-symbolic";label:"Faixa anterior";command:"Previous"}
    Transport{symbol:r.s.media.playing?"media-playback-pause-symbolic":"media-playback-start-symbolic";label:r.s.media.playing?"Pausar":"Continuar";command:"PlayPause";primary:true}
    Transport{symbol:"media-skip-forward-symbolic";label:"Próxima faixa";command:"Next"}
    Transport{symbol:"media-playlist-repeat";label:r.s.media.loop==="Track"?"Desativar loop":"Repetir música (Loop)";command:"loop";primary:r.s.media.loop==="Track"}
   }
   Note{visible:r.s.call===true;text:"Discord · microfone ativo há "+r.elapsed}
   RowLayout{visible:r.s.call===true;Key{text:r.s.micMuted?"Ativar mic":"Mutar mic";commandName:"mic"}Key{text:"Saída de som";commandName:"audio"}Key{text:"Abrir chamada";commandName:"discord"}}
   Rectangle {
    id: gamingCard
    Layout.fillWidth: true
    visible: !r.playerView && r.gamingActive && !r.s.call
    implicitHeight: gamingCardCol.implicitHeight + 20
    radius: 15
    border.width: 1
    border.color: "#2b4a3e"
    gradient: Gradient {
     orientation: Gradient.Horizontal
     GradientStop { position: 0; color: "#121d1a" }
     GradientStop { position: 1; color: "#121622" }
    }
    ColumnLayout {
     id: gamingCardCol
     anchors.fill: parent
     anchors.margins: 10
     spacing: 8
     RowLayout {
      Layout.fillWidth: true
      spacing: 6
      Rectangle {
       implicitWidth: gamingBadgeTxt.implicitWidth + 12
       implicitHeight: 20
       radius: 6
       color: "#1b362b"
       border.width: 1
       border.color: "#2f644e"
       Text {
        id: gamingBadgeTxt
        anchors.centerIn: parent
        text: "●  AO VIVO"
        color: "#8ff0bb"
        font.pixelSize: 9
        font.bold: true
       }
      }
      Note {
       Layout.fillWidth: true
       text: (r.gamingData?.game || "Jogo") + ((r.gamingData?.session_sec ?? 0) >= 60 ? (" · " + Math.floor((r.gamingData?.session_sec ?? 0) / 60) + "m") : ((r.gamingData?.session_sec ?? 0) > 0 ? (" · " + r.gamingData.session_sec + "s") : ""))
       color: "#d4dce8"
       font.pixelSize: 12
       font.bold: true
      }
      Rectangle {
       implicitWidth: fpsPillTxt.implicitWidth + 12
       implicitHeight: 22
       radius: 7
       color: "#292214"
       border.width: 1
       border.color: "#52401b"
       Text {
        id: fpsPillTxt
        anchors.centerIn: parent
        text: (r.gamingData?.fps ?? 0) > 0 ? (r.gamingData.fps + " FPS") : ((r.gamingData?.hz ?? 60) + " Hz")
        color: "#ffcf70"
        font.pixelSize: 11
        font.bold: true
       }
      }
     }
     RowLayout {
      Layout.fillWidth: true
      spacing: 6
      Repeater {
       model: [
        { label: "CPU", val: Number(r.gamingData?.cpu ?? 0), color: "#8ff0bb", sub: (r.gamingData?.cpu_ghz ?? 0) > 0 ? (r.gamingData.cpu_ghz + " GHz") : "Uso CPU" },
        { label: "GPU", val: Number(r.gamingData?.gpu ?? 0), color: "#78c8ff", sub: "Motor 3D" },
        { label: "RAM", val: Number(r.gamingData?.ram ?? 0), color: "#c1a0ff", sub: (r.gamingData?.ram_total ?? 0) > 0 ? ((r.gamingData.ram_used ?? 0) + "/" + r.gamingData.ram_total + " GB") : "Memória" }
       ]
       delegate: Rectangle {
        required property var modelData
        readonly property color barColor: modelData.val >= 85 ? "#ff7b7b" : (modelData.val >= 68 ? "#ffcf70" : modelData.color)
        Layout.fillWidth: true
        implicitHeight: 58
        radius: 10
        color: "#181c26"
        border.width: 1
        border.color: "#252b3a"
        ColumnLayout {
         anchors.fill: parent
         anchors.margins: 7
         spacing: 3
         RowLayout {
          Layout.fillWidth: true
          Text { text: modelData.label; color: "#9aa3b8"; font.pixelSize: 10; font.bold: true; Layout.fillWidth: true }
          Text { text: Math.round(modelData.val) + "%"; color: barColor; font.pixelSize: 12; font.bold: true }
         }
         Rectangle {
          Layout.fillWidth: true
          implicitHeight: 5
          radius: 3
          color: "#272d3d"
          Rectangle {
           height: parent.height
           radius: 3
           width: Math.max(4, parent.width * Math.max(0, Math.min(100, modelData.val)) / 100)
           color: barColor
           Behavior on width { NumberAnimation { duration: 320; easing.type: Easing.OutCubic } }
          }
         }
         Text {
          Layout.fillWidth: true
          text: modelData.sub
          color: "#768099"
          font.pixelSize: 9
          elide: Text.ElideRight
         }
        }
       }
      }
     }
     RowLayout {
      Layout.fillWidth: true
      spacing: 6
      Key {
       implicitHeight: 28
       text: r.s.mute ? "🔊 Ativar som" : "🔇 Silenciar"
       commandName: "mute"
      }
      Key {
       implicitHeight: 28
       text: "⚙ Ajustes"
       commandName: "config"
      }
     }
    }
   }
   Rectangle{
    Layout.fillWidth:true;implicitHeight:76;visible:!!r.match&&!r.tableStage;radius:15
    gradient:Gradient{orientation:Gradient.Horizontal
     GradientStop{position:0;color:r.shade(r.homeInk,0.48)}
     GradientStop{position:0.5;color:"#191b22"}
     GradientStop{position:1;color:r.shade(r.awayInk,0.42)}
    }
    RowLayout{anchors.fill:parent;anchors.margins:9
     ColumnLayout{Layout.preferredWidth:94;Image{Layout.alignment:Qt.AlignHCenter;Layout.preferredWidth:30;Layout.preferredHeight:30;source:r.match?r.match.home.logo:"";fillMode:Image.PreserveAspectFit}Note{Layout.alignment:Qt.AlignHCenter;Layout.maximumWidth:94;text:r.match?r.match.home.name:""}}
     ColumnLayout{Layout.fillWidth:true;spacing:0
      Note{Layout.alignment:Qt.AlignHCenter;color:"#87e8b3";font.pixelSize:10;text:r.match?.stage?r.match.stage+(r.spotlight?.final?" • FIM DE JOGO":r.match.leg?" • "+r.match.leg:""):r.match?(r.spotlight?.final?"FIM DE JOGO":r.spotlight?(r.spotlight.demo?"PRÉVIA  ·  ":"JOGO AO VIVO  ·  ")+r.matchClock:"AO VIVO  ·  "+r.matchClock):""}
      Note{Layout.alignment:Qt.AlignHCenter;font.pixelSize:24;font.bold:true;opacity:r.scoreReveal;text:r.match?Scores.score(r.match):""}
      Note{Layout.alignment:Qt.AlignHCenter;font.pixelSize:10;text:r.match?.stage?(r.matchClock||""):r.match?(r.match.home.pen!=null&&r.match.away.pen!=null?"Pênaltis "+r.match.home.pen+" : "+r.match.away.pen:r.match.cup):""}
     }
     ColumnLayout{Layout.preferredWidth:94;Image{Layout.alignment:Qt.AlignHCenter;Layout.preferredWidth:30;Layout.preferredHeight:30;source:r.match?r.match.away.logo:"";fillMode:Image.PreserveAspectFit}Note{Layout.alignment:Qt.AlignHCenter;Layout.maximumWidth:94;text:r.match?r.match.away.name:""}}
    }
   }
   ColumnLayout{Layout.fillWidth:true;visible:r.tableStage
    opacity:r.tableStage?1:0;Behavior on opacity{NumberAnimation{duration:420}}
    RowLayout{Image{Layout.preferredWidth:24;Layout.preferredHeight:24;source:r.match?.home.logo||""}
      Note{font.bold:true;text:(r.match?.home.name||"")+" · Classificação"}}
    Repeater{model:r.tableStage?r.rankings:[];delegate:RowLayout{required property var modelData;Layout.fillWidth:true
      Note{text:modelData.rank+"º"} Image{Layout.preferredWidth:17;Layout.preferredHeight:17;source:modelData.logo}
      Note{Layout.fillWidth:true;text:modelData.name}Note{text:modelData.points+" pts"}}}
   }
   Rectangle{visible:!r.playerView;Layout.fillWidth:true;implicitHeight:1;color:"#383944"}
   RowLayout{visible:!r.playerView;Layout.fillWidth:true
    Repeater {
     model:r.appLaunchers
     delegate:Button {
      id: appBtn
      required property var modelData
      Layout.fillWidth:true
      implicitHeight:40
      hoverEnabled:true
      focusPolicy:Qt.NoFocus
      Accessible.name:modelData.name
      IslandTip { visible: appBtn.hovered; text: modelData.name }
      background:Rectangle{radius:13;color:appBtn.down?"#485064":appBtn.hovered?"#353846":"#202127"}
      contentItem:Item {
       Image {
        anchors.centerIn:parent
        width:24;height:24
        source:modelData.icon||""
        sourceSize:Qt.size(128,128)
        fillMode:Image.PreserveAspectFit
        visible:source!==""
        smooth:true
        mipmap:true
       }
       Text {
        anchors.centerIn:parent
        visible:modelData.icon===""
        text:(modelData.name||"?").slice(0,1).toUpperCase()
        color:"#e4dcee"
        font.pixelSize:16
        font.bold:true
       }
      }
      onClicked: {
       if(modelData.command) islandBridge.openApp(modelData.command,modelData.arguments||"")
      }
     }
    }
   }
  }
  }
 }
}
