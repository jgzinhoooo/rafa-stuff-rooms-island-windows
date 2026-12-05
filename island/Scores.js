function roundName(value) {
    const name = (value || "").toLowerCase().replace(/[-_]/g," ")
    if (/quarter|last 8|round of 8/.test(name)) return "QUARTAS DE FINAL"
    if (/semi/.test(name)) return "SEMIFINAL"
    if (/round of 16|last 16|octav/.test(name)) return "OITAVAS DE FINAL"
    if (/^final(s)?$|grand final/.test(name)) return "FINAL"
    if (/round of 32|last 32/.test(name)) return "16 AVOS DE FINAL"
    if (/knockout|play ?off/.test(name)) return "PLAYOFF"
    return ""
}
function nextRound(stage) {
    return ({"PLAYOFF":"OITAVAS DE FINAL","16 AVOS DE FINAL":"OITAVAS DE FINAL","OITAVAS DE FINAL":"QUARTAS DE FINAL","QUARTAS DE FINAL":"SEMIFINAL","SEMIFINAL":"FINAL"})[stage] || ""
}
function score(game) {
    if (!game) return ""
    const h=game.home, a=game.away
    return h.pen!=null && a.pen!=null ? h.goals+" ("+h.pen+") : ("+a.pen+") "+a.goals : h.goals+" : "+a.goals
}
function qualifier(c) {
    if (c.series?.completed===false || (c.leg?.value||0)<(c.series?.totalCompetitions||0) ||
        (c.leg?.value===1 && c.series?.totalCompetitions!==1)) return ""
    const series=c.series?.competitors||[]
    const advanced=series.find(t=>t.winner===true) || c.competitors.find(t=>t.advance===true)
    if (advanced) return String(advanced.id)
    const [a,b]=c.competitors
    if (!b) return ""
    for (const field of ["shootoutScore","aggregateScore"]) {
        if (a[field]!=null && b[field]!=null && Number(a[field])!==Number(b[field]))
            return String(Number(a[field])>Number(b[field])?a.id:b.id)
    }
    if (c.series?.totalCompetitions>1 || c.leg?.value===2) return ""
    return String(c.competitors.find(t=>t.winner===true)?.id||"")
}
const featuredCups = {
    "775":"Champions League", "783":"Libertadores", "3951":"Copa do Rei",
    "8306":"Copa do Brasil", "776":"Europa League", "5454":"Sul-Americana",
    "606":"Copa do Mundo", "781":"Eurocopa", "780":"Copa América", "3918":"Copa da Inglaterra"
}
const TEAM_ALIASES = {
    "barca": "barcelona",
    "psg": "paris saint-germain",
    "mengao": "flamengo",
    "fla": "flamengo",
    "verdao": "palmeiras",
    "timao": "corinthians",
    "tricolor": "sao paulo",
    "spfc": "sao paulo",
    "galo": "atletico-mg",
    "atletico mg": "atletico-mg",
    "real": "real madrid",
    "city": "manchester city",
    "united": "manchester united",
    "inter": "internazionale",
    "brasil": "brazil",
    "espanha": "spain",
    "inglaterra": "england",
    "franca": "france",
    "alemanha": "germany",
    "portugal": "portugal",
    "argentina": "argentina"
}
function foldTeam(value) {
    return String(value || "")
        .toLowerCase()
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "")
        .replace(/[^a-z0-9\s-]/g, " ")
        .replace(/\s+/g, " ")
        .trim()
}
function matchesTeamQuery(teamObj, query) {
    const rawQ = foldTeam(query)
    if (!rawQ) return false
    const q = TEAM_ALIASES[rawQ] || rawQ
    const candidates = [
        teamObj?.displayName,
        teamObj?.shortDisplayName,
        teamObj?.name,
        teamObj?.abbreviation
    ]
    for (const c of candidates) {
        const fc = foldTeam(c)
        if (!fc) continue
        if (fc === q || fc.indexOf(q) >= 0 || (q.length >= 4 && q.indexOf(fc) >= 0)) return true
    }
    return false
}
function select(events, state="in", pinnedTeam="") {
    const matches = []
    for (const e of events) {
        const c = e.competitions[0], status = c.status || e.status
        if (status.type.state !== state) continue
        const teams = c.competitors
        const isPinned = !!pinnedTeam && teams.some(t => matchesTeamQuery(t.team, pinnedTeam))
        const followed = ["401882796","401879226"].includes(String(e.id)) || teams.some(t => ["83","819"].includes(String(t.team.id)) || ["Barcelona","FC Barcelona","Flamengo","Brazil","Spain","England"].includes(t.team.displayName))
        const leagueId=e.uid.split("~l:")[1]?.split("~")[0]
        const cup=featuredCups[leagueId] || ""
        const stage=roundName(e.season?.slug) || roundName(c.series?.title)
        const knockout=!!stage
        const featuredRound=(stage==="FINAL" && !!cup) || (knockout && ["775","783"].includes(leagueId))
        const saturdayLeague=["700","740"].includes(leagueId) && new Date(e.date).getDay()===6
        if (!isPinned && !followed && !featuredRound && !saturdayLeague) continue
        const side = t => ({id:t.team.id,name:t.team.shortDisplayName || t.team.displayName, logo:t.team.logo||"", goals:String(t.score ?? "0"), pen:t.shootoutScore})
        const h = teams.find(t=>t.homeAway==="home"), a=teams.find(t=>t.homeAway==="away")
        if(h&&a) matches.push({id:e.id,pinned:isPinned,home:side(h),away:side(a),saturdayLeague:saturdayLeague,stage:stage, nextStage:nextRound(stage), leg:c.leg?.value===1?"Ida":c.leg?.value===2?"Volta":"", qualified:knockout && state==="post"?qualifier(c):"",leagueId:e.uid.split("~l:")[1]?.split("~")[0],year:e.season?.year,date:e.date,period:status.period,clockState:status.type.name,clockSeconds:status.clock,clock:status.type.shortDetail || status.displayClock,cup:cup, table:!knockout && !/friendly|amistoso/i.test((e.season||{}).slug||"")})
    }
    return matches
}

function newGoals(previous, game, details) {
    const alerts = []
    if (!previous) return alerts
    for (const side of ["home","away"]) {
        const team = game[side]
        const count = Number(team.goals)
        const before = Number(previous[side].goals)
        const plays = (details || []).filter(p => p.scoringPlay && !p.shootout && String(p.team?.id)===String(team.id))
        for (let i=before; i<count; i++) {
            const play = plays.length===count ? plays[i] : null
            const player = play?.athletesInvolved?.[0]
            alerts.push(Object.assign({},game,{final:false,qualified:"",goal:{
                club:team.name, logo:team.logo, minute:play?.clock?.displayValue||"",
                seconds:play?.clock?.value??Infinity, penalty:play?.penaltyKick===true,
                own:play?.ownGoal===true, player:player?.displayName||"", athlete:player?.id||""
            }}))
        }
    }
    return alerts.sort((a,b)=>a.goal.seconds-b.goal.seconds)
}

function syncClock(game, previous, timestamp) {
    const reading = /^(\d+)[′']?(?:\s*\+\s*(\d+))?[′']?$/.exec(game.clock)
    if (!reading || !["STATUS_FIRST_HALF","STATUS_SECOND_HALF","STATUS_FIRST_HALF_EXTRA_TIME","STATUS_SECOND_HALF_EXTRA_TIME","STATUS_EXTRA_TIME"].includes(game.clockState)) return
    const seconds = Number(game.clockSeconds)
    const unchanged = previous?.clockAnchor != null && previous.clock===game.clock &&
                      previous.clockState===game.clockState && previous.clockSeconds===game.clockSeconds
    const fraction = Number.isFinite(seconds) ? seconds % 60 : 0
    game.clockAnchor = unchanged ? previous.clockAnchor : timestamp-fraction*1000
    game.clockMinute = Number(reading[1])+Number(reading[2]||0)
    game.periodEnd = reading[2] ? Number(reading[1]) : ({1:45,2:90,3:105,4:120})[game.period]
}
function clockLabel(game, timestamp) {
    if (!game || game.clockAnchor==null) return game?.clock||""
    // Limit estimates if the feed stalls, especially around half-time.
    const elapsed = Math.max(0, Math.min(90000,timestamp-game.clockAnchor))
    const minute = game.clockMinute + Math.floor(elapsed/60000)
    return (game.periodEnd && minute>game.periodEnd ? game.periodEnd+"+"+(minute-game.periodEnd) : minute)+"′"
}

function liveSelection(candidates, lockedId) {
    const pinned=candidates.filter(m=>m.pinned)
    if (pinned.length) {
        pinned.sort((a,b)=>Date.parse(a.date)-Date.parse(b.date) || String(a.id).localeCompare(String(b.id)))
        return [pinned[0]]
    }
    const finals=candidates.filter(m=>m.cup && m.stage==="FINAL")
    const knockout=candidates.filter(m=>m.cup && m.stage)
    const tournaments=candidates.filter(m=>m.cup)
    const saturday=candidates.filter(m=>m.saturdayLeague)
    const pool=[finals,knockout,tournaments,saturday].find(group=>group.length)
    if (!pool) return candidates
    const locked=pool.find(m=>m.id===lockedId)
    pool.sort((a,b)=>Date.parse(a.date)-Date.parse(b.date) || String(a.id).localeCompare(String(b.id)))
    return [locked || pool[0]]
}

function cardUpdates(game, plays, ledger, initialized) {
    const alerts=[]
    const counts={}
    // Scoreboard snapshots may revise the timestamp of an existing booking.
    // Use its occurrence within the current match report, not the clock.
    for (const p of (plays||[]).slice().sort((a,b)=>a.clock?.value-b.clock?.value)) {
        const explicit=/second yellow|yellow.?red/i.test(p.type?.text||"")
        if (!p.yellowCard && !p.redCard && !explicit) continue
        const team=[game.home,game.away].find(t=>String(t.id)===String(p.team?.id))
        if (!team) continue
        const player=p.athletesInvolved?.[0]
        const who=team.id+"/"+(player?.id||player?.displayName||"unknown")
        const at=p.clock?.displayValue||""
        const group=who+"/"+(explicit?"second":p.redCard?"red":"yellow")
        counts[group]=(counts[group]||0)+1
        const key=group+"/"+counts[group]
        const second=explicit || (!p.redCard && !!player && counts[group]===2)
        if (ledger.seen[key]) continue
        ledger.seen[key]=true
        if(initialized)alerts.push(Object.assign({},game,{qualified:"",final:false,
            alertKey:"card/"+game.id+"/"+key,booking:{kind:second?"second":p.redCard?"red":"yellow",
            minute:at,player:player?.displayName||"Jogador não informado",athlete:player?.id||"",
            club:team.name,logo:team.logo}}))
    }
    return alerts
}

function substitutionAlerts(game, events, favorites, seen, initialized) {
    const alerts=[]
    for (const play of events) {
        if(play.type?.type!=="substitution")continue
        const team=[game.home,game.away].find(t=>String(t.id)===String(play.team?.id))
        const pair=play.participants || []
        if(!team || pair.length!==2)continue
        for(let i=0;i<2;i++){
            const player=pair[i]?.athlete
            if(!player?.id)continue
            const key=[game.id,play.id||play.clock?.value,player.id,i].join("/")
            if(seen[key])continue
            seen[key]=true
            if(!initialized || !favorites.includes(String(player.id)))continue
            alerts.push(Object.assign({},game,{final:false,qualified:"",alertKey:"sub/"+key,
                substitution:{incoming:i===0,player:player.displayName,athlete:player.id,
                    minute:play.clock?.displayValue||"",club:team.name,logo:team.logo}}))
        }
    }
    return alerts
}

function cancelledGoals(game, commentary, seen, initialized) {
    const alerts=[]
    for(const entry of commentary||[]){
        const text=entry.text||""
        if(!/\bVAR Decision:\s*No Goal\b|\bgoal (?:has been |is |was )?(?:disallowed|ruled out|overturned)\b/i.test(text))continue
        if(/\b(?:possible|potential|checking|check for)\b/i.test(text))continue
        const minute=entry.time?.displayValue||""
        const key="var/"+game.id+"/"+(entry.play?.id||minute)
        if(seen[key])continue
        seen[key]=true
        const reason=/\boffside\b/i.test(text)?"Impedimento":/\bhandball\b/i.test(text)?"Toque de mão":/\bfoul\b/i.test(text)?"Falta":""
        if(initialized)alerts.push(Object.assign({},game,{qualified:"",final:false,alertKey:key,review:{minute,reason}}))
    }
    return alerts
}

function revisedCards(game, commentary, seen, initialized) {
    const alerts=[]
    for(const entry of commentary||[]){
        const message=(entry.text||"").trim()
        if(!/^VAR Decision:/i.test(message))continue
        const decision=message.replace(/^VAR Decision:\s*/i,"")
        let original="", applied="", player=""
        const change=/^(?:card|yellow card|red card) (upgraded|downgraded)\b(?: to (?:a )?(?:red|yellow) card)?\s*(.*)/i.exec(decision)
        if(change){
            const up=change[1].toLowerCase()==="upgraded"
            original=up?"yellow":"red";applied=up?"red":"yellow";player=change[2]
        }else{
            const removal=/^(?:no (yellow|red) card|(yellow|red) card (?:cancelled|canceled|rescinded|overturned))\b\s*(.*)/i.exec(decision)
            if(!removal)continue
            original=(removal[1]||removal[2]).toLowerCase();player=removal[3]
            // A "no card" decision alone does not establish an earlier booking.
            if(/^no /i.test(decision))continue
        }
        const minute=entry.time?.displayValue||""
        const key="card-review/"+game.id+"/"+(entry.play?.id||decision)
        if(seen[key])continue
        seen[key]=true
        if(initialized)alerts.push(Object.assign({},game,{qualified:"",final:false,alertKey:key,
            review:{original,applied,player:player.replace(/^[\s:,-]+|[.\s]+$/g,""),minute}}))
    }
    return alerts
}
