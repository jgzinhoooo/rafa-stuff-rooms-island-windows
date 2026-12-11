function scorers(match, plays) {
    if (!Array.isArray(plays)) return undefined
    const result = {home: [], away: []}
    for (const play of plays) {
        if (!play?.scoringPlay || play.shootout) continue
        const id = String(play.team?.id ?? "")
        const side = ["home", "away"].find(key => String(match[key].id) === id)
        const player = play.athletesInvolved?.[0] || play.participants?.[0]?.athlete
        if (!side || !player?.displayName) continue
        result[side].push({name: player.displayName + (play.ownGoal ? " (GC)" : ""),
                           minute: play.clock?.displayValue || ""})
    }
    return result
}

function statistics(match, summary) {
    const teams = summary?.boxscore?.teams
    if (!Array.isArray(teams)) return []
    const metrics = [
        ["possessionPct", "Posse de bola"],
        ["totalShots", "Finalizações"],
        ["shotsOnTarget", "Chutes no gol"],
        ["wonCorners", "Escanteios"],
        ["yellowCards", "Cartões amarelos"],
        ["redCards", "Cartões vermelhos"]
    ]
    const home = teams.find(team => String(team?.team?.id) === String(match.home.id))?.statistics
    const away = teams.find(team => String(team?.team?.id) === String(match.away.id))?.statistics
    if (!Array.isArray(home) || !Array.isArray(away)) return []
    const values = (stats, key) => stats.find(item => item?.name === key)?.displayValue
    const rows = []
    for (const [key, label] of metrics) {
        const left = values(home, key)
        const right = values(away, key)
        if (left == null || right == null || left === "" || right === "") continue
        const unit = key === "possessionPct" ? "%" : ""
        const display = value => String(value).endsWith(unit) ? String(value) : String(value) + unit
        rows.push({label: label, home: display(left), away: display(right)})
    }
    return rows
}

function snapshot(match, details, clock) {
    if (!match?.home || !match?.away) return match
    const side = entry => {
        const id = String(entry.id ?? "")
        const crest = /^[0-9]{1,8}$/.test(id) ? "/api/v1/football/crest?id=" + id : ""
        return Object.assign({}, entry, {crest: crest})
    }
    return Object.assign({}, match, {
        home: side(match.home), away: side(match.away), clock: clock || match.clock,
        stats: details?.stats || [],
        scorers: match.scorers || details?.scorers
    })
}
