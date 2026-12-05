function collapseRepeats(s) {
    return s.replace(/(.)\1{2,}/g, "$1$1");
}

function normalize(text) {
    return collapseRepeats(
        String(text || "")
            .toLowerCase()
            .normalize("NFD")
            .replace(/[\u0300-\u036f]/g, "")
            .replace(/[^\w\s+*\/%().,?-]/g, " ")
            .replace(/\s+/g, " ")
            .trim()
    );
}

function phonetic(word) {
    return normalize(word)
        .replace(/^h/, "")
        .replace(/ch/g, "x")
        .replace(/sh/g, "x")
        .replace(/ph/g, "f")
        .replace(/qu/g, "k")
        .replace(/[cq]/g, "k")
        .replace(/[z]/g, "s")
        .replace(/ss/g, "s")
        .replace(/y/g, "i")
        .replace(/w/g, "v")
        .replace(/(.)\1+/g, "$1");
}

function editDist(a, b) {
    const la = a.length, lb = b.length;
    if (la === 0) return lb;
    if (lb === 0) return la;
    if (Math.abs(la - lb) > 3) return 99;
    const d = [];
    for (let i = 0; i <= la; i++) {
        d[i] = [i];
    }
    for (let j = 0; j <= lb; j++) {
        d[0][j] = j;
    }
    for (let i = 1; i <= la; i++) {
        for (let j = 1; j <= lb; j++) {
            const cost = a[i - 1] === b[j - 1] ? 0 : 1;
            let val = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost);
            if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) {
                val = Math.min(val, d[i - 2][j - 2] + cost);
            }
            d[i][j] = val;
        }
    }
    return d[la][lb];
}

function isSubsequence(q, t) {
    let qi = 0;
    for (let ti = 0; ti < t.length && qi < q.length; ti++) {
        if (t[ti] === q[qi]) qi++;
    }
    return qi === q.length;
}

function matchScore(rawQuery, rawTarget) {
    const q = normalize(rawQuery);
    const t = normalize(rawTarget);
    if (!q || !t) return 0;
    if (t === q) return 100;
    if (t.startsWith(q)) return 94;

    const tWords = t.split(" ").filter(Boolean);
    for (const w of tWords) {
        if (w.startsWith(q)) return 88;
    }
    if (t.indexOf(q) >= 0) return 80;

    // Full-string or word-level typo tolerance (handles e.g. "chorme" -> "chrome", "spotfy" -> "spotify")
    const qWords = q.split(" ").filter(Boolean);
    let bestWordScore = 0;

    if (qWords.length === 1) {
        const qw = qWords[0];
        const qp = phonetic(qw);
        const maxEdits = qw.length <= 3 ? 1 : (qw.length <= 6 ? 2 : 3);
        for (const tw of tWords) {
            const ed = editDist(qw, tw);
            if (ed <= maxEdits) {
                const s = 76 - ed * 9 - Math.abs(qw.length - tw.length) * 2;
                if (s > bestWordScore) bestWordScore = s;
            }
            const tp = phonetic(tw);
            const ped = editDist(qp, tp);
            if (ped <= Math.max(1, maxEdits - 1)) {
                const s = 72 - ped * 9;
                if (s > bestWordScore) bestWordScore = s;
            }
        }
        const fullEd = editDist(qw, t.replace(/\s+/g, ""));
        if (fullEd <= maxEdits) {
            bestWordScore = Math.max(bestWordScore, 74 - fullEd * 8);
        }
        if (bestWordScore === 0 && qw.length >= 2 && isSubsequence(qw, t)) {
            bestWordScore = 52;
        }
    } else {
        let total = 0;
        let matched = 0;
        for (const qw of qWords) {
            let best = 0;
            const maxEdits = qw.length <= 3 ? 1 : 2;
            for (const tw of tWords) {
                if (tw.startsWith(qw)) best = Math.max(best, 85);
                else if (tw.indexOf(qw) >= 0) best = Math.max(best, 76);
                else {
                    const ed = editDist(qw, tw);
                    if (ed <= maxEdits) best = Math.max(best, 70 - ed * 10);
                }
            }
            if (best > 0) {
                total += best;
                matched++;
            }
        }
        if (matched === qWords.length) {
            bestWordScore = Math.round(total / qWords.length);
        }
    }
    return Math.max(0, bestWordScore);
}

const KNOWN_TERMS = {
    "hortifruti": ["hortifruti", "ortifruti", "hotifruti", "hortifrut", "hortifrute", "ortfruti", "hortfruti", "sacolao"],
    "supermercado": ["supermercado", "mercado", "supermecado", "mecado", "hipermercado", "atacadao", "assai", "carrefour"],
    "farmácia": ["farmacia", "famarci", "framacia", "farmasia", "drogaria", "drograria", "drogasil", "pague menos"],
    "hospital": ["hospital", "hospitl", "osptal", "pronto socorro", "upa", "clinica", "posto de saude"],
    "restaurante": ["restaurante", "resturante", "retaurante", "almoco", "jantar", "churrascaria", "comida"],
    "pizzaria": ["pizzaria", "pizaria", "pizza"],
    "lanchonete": ["lanchonete", "hamburgueria", "lanche", "burger", "mcdonalds", "burguer"],
    "padaria": ["padaria", "padria", "panificadora"],
    "posto de gasolina": ["posto", "postu", "gasolina", "gazolina", "combustivel", "etanol", "alcool"],
    "academia": ["academia", "acdemia", "academa", "musculacao", "smartfit"],
    "banco": ["banco", "bnco", "caixa eletronico", "caixa", "itau", "bradesco", "santander", "nubank"],
    "lotérica": ["loterica", "loteria"],
    "correios": ["correios", "coreios", "correio", "sedex"],
    "shopping": ["shopping", "shoping", "shopin", "centro comercial"],
    "pet shop": ["petshop", "pet shop", "veterinario", "veterinaria", "agropecuaria"],
    "oficina mecânica": ["oficina", "mecanica", "mecanico", "borracharia"],
    "estacionamento": ["estacionamento", "estacionar", "vaga"],
    "barbearia": ["barbearia", "barberia", "cabeleireiro", "salao"],
    "cafeteria": ["cafeteria", "cafe"],
    "aeroporto": ["aeroporto", "areoporto"],
    "metrô": ["metro", "estacao de metro"],
    "rodoviária": ["rodoviaria", "onibus", "terminal"],
    "hotel": ["hotel", "pousada", "hospedagem"],
    "cinema": ["cinema", "cinemark"],
    "parque": ["parque", "praca"],
    "praia": ["praia"],
    "cartório": ["cartorio"],
    "delegacia": ["delegacia", "policia"]
};

const PROXIMITY_WORDS = [
    "perto", "pertu", "prto", "mais perto", "proximo", "proxima", "proxmo",
    "aqui perto", "ao lado", "vizinho", "regiao", "bairro", "onde tem",
    "onde fica", "ondefica", "como chegar", "chegar", "rota", "caminho",
    "endereco", "endereo", "mapa", "maps", "localizacao", "localisacao",
    "aberto agora", "aberta agora", "distancia"
];

function correctTokens(rawQuery) {
    const qNorm = normalize(rawQuery);
    const words = qNorm.split(" ").filter(Boolean);
    const allDict = [];
    for (const canonical in KNOWN_TERMS) {
        allDict.push({ canonical: canonical, key: normalize(canonical) });
        for (const v of KNOWN_TERMS[canonical]) {
            allDict.push({ canonical: canonical, key: normalize(v) });
        }
    }
    const fixedWords = [];
    let changed = false;
    let detectedPlace = "";
    let detectedProximity = false;

    for (let i = 0; i < words.length; i++) {
        const w = words[i];
        const twoWord = (i + 1 < words.length) ? (w + " " + words[i + 1]) : "";
        let matched = false;

        // Check proximity terms (1 or 2 words)
        for (const p of PROXIMITY_WORDS) {
            if ((twoWord && editDist(twoWord, p) <= 1) || editDist(w, p) <= (w.length <= 4 ? 1 : 2)) {
                detectedProximity = true;
            }
        }

        // Check known place terms with fuzzy tolerance
        if (w.length >= 4) {
            let bestCand = null;
            let bestEd = 99;
            for (const entry of allDict) {
                const maxEd = entry.key.length <= 5 ? 1 : 2;
                const ed = editDist(w, entry.key);
                if (ed <= maxEd && ed < bestEd) {
                    bestEd = ed;
                    bestCand = entry;
                } else {
                    const ped = editDist(phonetic(w), phonetic(entry.key));
                    if (ped <= 1 && entry.key.length >= 5 && 1 < bestEd) {
                        bestEd = 1;
                        bestCand = entry;
                    }
                }
            }
            if (bestCand) {
                detectedPlace = bestCand.canonical;
                if (normalize(bestCand.canonical) !== w) changed = true;
                fixedWords.push(bestCand.canonical);
                matched = true;
            }
        }
        if (!matched) {
            let proxFix = w;
            if (editDist(w, "perto") <= 1 && w !== "perto") { proxFix = "perto"; changed = true; detectedProximity = true; }
            else if (editDist(w, "proximo") <= 2 && w.startsWith("prox")) { proxFix = "próximo"; changed = true; detectedProximity = true; }
            else if (editDist(w, "melhor") <= 1 && w.startsWith("melh")) { proxFix = "melhor"; changed = true; }
            else if (editDist(w, "agora") <= 1 && w.startsWith("agor")) { proxFix = "agora"; changed = true; }
            fixedWords.push(proxFix);
        }
    }

    // Check explicit question typos
    let corrected = fixedWords.join(" ");
    corrected = corrected
        .replace(/\bmais perto\b/g, "perto de mim")
        .replace(/\bpertu\b/g, "perto de mim");

    return {
        original: rawQuery.trim(),
        normalized: qNorm,
        corrected: corrected,
        changed: changed,
        detectedPlace: detectedPlace,
        detectedProximity: detectedProximity
    };
}

function tryEvalMath(rawQuery) {
    const cleaned = String(rawQuery || "")
        .trim()
        .replace(/×/g, "*")
        .replace(/÷/g, "/")
        .replace(/(\d)\s*[xX]\s*(\d)/g, "$1*$2")
        .replace(/,/g, ".")
        .replace(/=$/, "")
        .trim();
    if (!/^[0-9+\-*/%().\s]+$/.test(cleaned)) return null;
    if (!/[+\-*/%]/.test(cleaned)) return null;
    if (!/\d/.test(cleaned)) return null;
    try {
        const fn = new Function("return (" + cleaned + ")");
        const val = fn();
        if (typeof val === "number" && isFinite(val)) {
            const formatted = Number.isInteger(val) ? String(val) : String(Number(val.toFixed(6)));
            return formatted;
        }
    } catch (e) {}
    return null;
}

function buildSmartActions(rawQuery, appsCount, filesCount) {
    const raw = String(rawQuery || "").trim();
    if (!raw) return { actions: [], prioritize: false };

    const info = correctTokens(raw);
    const q = info.normalized;
    const actions = [];
    let prioritize = false;

    // 0. Scoreboard team command ("scoreboard barcelona", "placar flamengo", "scoreboard auto")
    if (/^(scoreboard|placar)\b/.test(q)) {
        const team = raw.replace(/^(scoreboard|placar)\s*/i, "").trim();
        const tNorm = normalize(team);
        if (!tNorm || ["auto", "reset", "off", "limpar", "clear"].indexOf(tNorm) >= 0) {
            actions.push({
                name: "Placar automático (todos os times seguidos)",
                subtitle: "Limpar time fixado e voltar à seleção padrão",
                kind: "action",
                iconText: "⚽",
                badge: "PLACAR",
                scoreboardTeam: ""
            });
        } else {
            actions.push({
                name: "Buscar placar ao vivo: " + team,
                subtitle: "Mostra o jogo de " + team + " no lugar dos outros",
                kind: "action",
                iconText: "⚽",
                badge: "PLACAR",
                scoreboardTeam: team
            });
        }
        return { actions: actions, prioritize: true };
    }

    // 1. Live math evaluation
    const calcResult = tryEvalMath(raw);
    if (calcResult !== null) {
        prioritize = true;
        actions.push({
            name: "= " + calcResult,
            subtitle: "Resultado de " + raw + " · Pressione Enter para copiar",
            kind: "action",
            iconText: "＝",
            badge: "CALC",
            copyText: calcResult
        });
    }

    // 2. Builtin system/Island actions (with typo-tolerant matching)
    const builtin = [
        { name: "Abrir Island Config", keys: "config configuracoes ajustes settings preferencias", kind: "action", iconText: "⚙", badge: "AÇÃO", actCmd: "config" },
        { name: "Logs de atualização", keys: "logs atualizacao changelog versao novidades", kind: "action", iconText: "📝", badge: "AÇÃO", actCmd: "logs" },
        { name: "Bloquear tela", keys: "bloquear lock travar tela suspender", kind: "action", iconText: "🔒", badge: "AÇÃO", actCmd: "lock_screen" },
        { name: "Pasta Downloads", keys: "downloads baixar pasta", kind: "action", iconText: "📁", badge: "PASTA", actCmd: "open_downloads" },
        { name: "Pasta Documentos", keys: "documentos pasta", kind: "action", iconText: "📁", badge: "PASTA", actCmd: "open_documents" }
    ];
    for (const b of builtin) {
        const s = Math.max(matchScore(q, b.name), matchScore(q, b.keys));
        if (s >= 68) {
            actions.push(Object.assign({}, b, { _score: s }));
        }
    }

    // 3. Location / Maps / Waze intent
    const isLocation = info.detectedProximity || !!info.detectedPlace ||
        /\b(onde fica|onde tem|como chegar|perto de mim|no mapa|google maps|waze|localizacao|endereco)\b/.test(q);
    if (isLocation && raw.length >= 3) {
        prioritize = true;
        const mapsQuery = info.detectedPlace
            ? (info.detectedProximity ? (info.detectedPlace + " perto de mim") : info.detectedPlace)
            : (info.changed ? info.corrected : raw);
        const mapsHint = (info.changed || info.detectedPlace)
            ? ("Entendido: \"" + mapsQuery + "\" · Ver no mapa perto de você")
            : "Ver locais próximos no Google Maps";
        actions.push({
            name: "Abrir no Google Maps: " + mapsQuery,
            subtitle: mapsHint,
            kind: "action",
            iconText: "🗺",
            badge: "MAPS",
            url: "https://www.google.com/maps/search/?api=1&query=" + encodeURIComponent(mapsQuery)
        });
        actions.push({
            name: "Traçar rota no Waze: " + (info.detectedPlace || raw),
            subtitle: "Navegação e rotas até o local",
            kind: "action",
            iconText: "🚗",
            badge: "WAZE",
            url: "https://waze.com/ul?q=" + encodeURIComponent(info.detectedPlace || mapsQuery) + "&navigate=yes"
        });
        actions.push({
            name: "Pesquisar locais no Google: " + mapsQuery,
            subtitle: "Horários, avaliações e telefone",
            kind: "action",
            iconText: "🌐",
            badge: "WEB",
            url: "https://www.google.com/search?q=" + encodeURIComponent(mapsQuery)
        });
        return { actions: actions, prioritize: true };
    }

    // 4. Weather intent (typo-tolerant)
    const isWeather = /\b(tempo|clima|previsao|chover|chuva|temperatura|calor|frio)\b/.test(q) ||
        matchScore(q, "previsao do tempo") >= 70 || matchScore(q, "vai chover") >= 72;
    if (isWeather && raw.length >= 4) {
        prioritize = true;
        actions.push({
            name: "Ver previsão do tempo no Google",
            subtitle: "Clima atual e próximos dias",
            kind: "action",
            iconText: "🌤",
            badge: "CLIMA",
            url: "https://www.google.com/search?q=" + encodeURIComponent(raw)
        });
    }

    // 5. Shopping / Price intent
    const isShopping = /\b(comprar|preco|valor|barato|promocao|mercadolivre|mercado livre|amazon|shopee)\b/.test(q);
    if (isShopping && raw.length >= 4) {
        prioritize = true;
        actions.push({
            name: "Buscar no Google Shopping: " + raw,
            subtitle: "Comparar preços e lojas",
            kind: "action",
            iconText: "🛒",
            badge: "LOJA",
            url: "https://www.google.com/search?tbm=shop&q=" + encodeURIComponent(raw)
        });
        actions.push({
            name: "Buscar no Mercado Livre: " + raw,
            kind: "action",
            iconText: "📦",
            badge: "ML",
            url: "https://lista.mercadolivre.com.br/" + encodeURIComponent(raw.replace(/^(comprar|preco|valor)\s+/i, ""))
        });
    }

    // 6. YouTube / Media intent
    const isVideo = q.startsWith("yt ") || q.startsWith("youtube ") ||
        /\b(youtube|video|assistir|como fazer|tutorial|musica|ouvir|podcast|trailer|gameplay)\b/.test(q);
    if (isVideo && raw.length >= 3) {
        const ytQ = q.startsWith("yt ") ? raw.slice(3).trim() : (q.startsWith("youtube ") ? raw.slice(8).trim() : raw);
        if (ytQ) {
            if (q.startsWith("yt ") || q.startsWith("youtube ")) prioritize = true;
            actions.push({
                name: "Pesquisar no YouTube: " + ytQ,
                subtitle: "Abrir vídeos e tutoriais",
                kind: "action",
                iconText: "▶",
                badge: "YT",
                url: "https://www.youtube.com/results?search_query=" + encodeURIComponent(ytQ)
            });
        }
    }

    // 7. Question / AI / General Web intent
    if (raw.length >= 2) {
        const isQuestion = raw.endsWith("?") || q.startsWith("gpt ") || q.startsWith("chatgpt ") ||
            /^(como|porque|por que|o que|oq|quem|quando|quanto|qual|quais|explica|explicar|resume|resuma|traduz|traduza|escreva|cria|crie)\b/.test(q) ||
            q.indexOf(" ") >= 0;
        if (isQuestion) prioritize = prioritize || (appsCount === 0 && filesCount === 0);

        const gptPrompt = q.startsWith("chatgpt ") ? raw.slice(8).trim() : (q.startsWith("gpt ") ? raw.slice(4).trim() : raw);
        if (gptPrompt) {
            actions.push({
                name: "Perguntar ao ChatGPT: " + gptPrompt,
                subtitle: isQuestion ? "Resposta rápida com IA" : "Abrir pergunta no ChatGPT",
                kind: "action",
                iconText: "✨",
                badge: "IA",
                url: "https://chatgpt.com/?q=" + encodeURIComponent(gptPrompt)
            });
        }
        actions.push({
            name: "Pesquisar no Google: " + raw,
            kind: "action",
            iconText: "🌐",
            badge: "WEB",
            url: "https://www.google.com/search?q=" + encodeURIComponent(raw)
        });
        if (!isVideo && appsCount === 0 && filesCount === 0) {
            actions.push({
                name: "Pesquisar no YouTube: " + raw,
                kind: "action",
                iconText: "▶",
                badge: "YT",
                url: "https://www.youtube.com/results?search_query=" + encodeURIComponent(raw)
            });
        }
    }

    return { actions: actions, prioritize: prioritize };
}
