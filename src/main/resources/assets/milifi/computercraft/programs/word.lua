-- word - Textverarbeitung fuer ComputerCraft, aus Milchmanns Little Fixes (milifi).
--
-- Schreibt wie auf der Druckseite: 25 Zeichen breit, 21 Zeilen je Seite, mit
-- Zeilenumbruch, Farben, Speichern, Oeffnen und Importieren von Textdateien.
-- Gedruckt wird Farbe fuer Farbe: Ein Drucker hat immer nur eine Tinte, also
-- laeuft jede Seite fuer jede ihrer Farben einmal durch den Drucker - erst alles
-- Schwarze, dann Rot, Blau und so weiter. Papier und Tinte (Farbstoffe) holt word
-- dabei selbst aus einer Truhe, die wie der Drucker am Computer haengt - dafuer
-- braucht es Plethora. Ohne Truhe sagt word, was einzulegen ist.
--
-- Aufruf: word [datei]
--
-- Hinweise zum Code: Farben werden als Index 0..15 gefuehrt, genau wie die
-- Zeichen von term.blit ("0" = weiss ... "f" = schwarz). Ein Absatz ist ein
-- Text und ein gleich langer Farbstring. Der Cursor steht VOR dem Zeichen ci
-- im Absatz cp.

local tArgs = { ... }

local PAGE_W, PAGE_H = 25, 21
local HEX = "0123456789abcdef"
local BLACK = 15
local FORMAT = "milifi-word"
local EXT = ".wrd"
local MAX_IMPORT = 250000
local unpack = table.unpack or unpack

local COLOR_NAMES = { [0] = "Weiß", "Orange", "Magenta", "Hellblau", "Gelb", "Hellgrün",
    "Rosa", "Grau", "Hellgrau", "Türkis", "Violett", "Blau", "Braun", "Grün", "Rot", "Schwarz" }
-- Der Farbstoff, den der Drucker fuer die Farbe braucht (Schaden 15 - Index).
local DYE_NAMES = { [0] = "Knochenmehl", "Oranger Farbstoff", "Magenta Farbstoff",
    "Hellblauer Farbstoff", "Löwenzahngelb", "Hellgrüner Farbstoff", "Rosa Farbstoff",
    "Grauer Farbstoff", "Hellgrauer Farbstoff", "Türkiser Farbstoff", "Violetter Farbstoff",
    "Lapislazuli", "Kakaobohnen", "Kaktusgrün", "Rosenrot", "Tintenbeutel" }

-- Druckreihenfolge: erst alles Schwarze, dann Rot, Blau, Gruen und die uebrigen.
local ORDER = { 15, 14, 11, 13, 12, 10, 9, 7, 8, 1, 2, 3, 4, 5, 6, 0 }
local RANK = {}
for k, col in ipairs(ORDER) do RANK[col] = k end

local function hexOf(i) return HEX:sub(i + 1, i + 1) end
local function idxOf(ch)
    local i = HEX:find(ch, 1, true)
    return i and i - 1 or BLACK
end
local rep = string.rep

-- ----------------------------------------------------------------------
-- Bildschirm
-- ----------------------------------------------------------------------

local adv = term.isColor and term.isColor() or false
local sw, sh = term.getSize()
local C
local function palette()
    if adv then
        C = { outside = "7", paper = "0", headFg = "8", headBg = "7", barFg = "f", barBg = "8",
            hiFg = "0", hiBg = "b", stFg = "f", stBg = "8", warn = "e", sel = "3", selAlt = "9",
            whiteBg = "8", popFg = "f", popBg = "0", popDim = "7" }
    else
        C = { outside = "f", paper = "0", headFg = "0", headBg = "f", barFg = "f", barBg = "0",
            hiFg = "0", hiBg = "f", stFg = "f", stBg = "0", warn = "f", sel = "f", selAlt = "f",
            whiteBg = "0", popFg = "f", popBg = "0", popDim = "f" }
    end
end
palette()

local viewTop, viewBottom, viewH, x0
local function geometry()
    sw, sh = term.getSize()
    viewTop = 2
    viewBottom = sh - 2
    viewH = math.max(1, viewBottom - viewTop + 1)
    x0 = math.max(1, math.floor((sw - PAGE_W) / 2) + 1)
end
geometry()

local function fit(s, n)
    if #s > n then return s:sub(1, n) end
    return s .. rep(" ", n - #s)
end

local function blitAt(y, text, fg, bg)
    term.setCursorPos(1, y)
    term.blit(text, fg, bg)
end

-- ----------------------------------------------------------------------
-- Dokument
-- ----------------------------------------------------------------------

local doc = { paras = { { t = "", c = "" } }, path = nil, suggest = nil, dirty = false }
local cp, ci = 1, 1
local anchor = nil          -- Anfang einer Markierung: { absatz, index }
local color = BLACK         -- Schreibfarbe
local goalCol = nil         -- Spalte fuer Hoch/Runter
local scroll = 0            -- oberste sichtbare Zeile der Ansicht (0-basiert)

local lines, firstLine, stats

local function invalidate()
    lines, firstLine, stats = nil, nil, nil
end

local function touch(p)
    p.segs = nil
    invalidate()
    doc.dirty = true
end

--- Zeilenumbruch eines Absatzes: Liste von { von, bis } (bis einschliesslich).
-- Umbrochen wird am letzten Leerzeichen, das noch passt; das Leerzeichen bleibt
-- am Ende der Zeile. Ein Wort, laenger als die Zeile, wird hart getrennt.
local function wrap(t, width)
    width = width or PAGE_W
    local n = #t
    local segs = {}
    if n == 0 then
        segs[1] = { 1, 0 }
        return segs
    end
    local s = 1
    while s <= n do
        if n - s + 1 <= width then
            segs[#segs + 1] = { s, n }
            break
        end
        local brk
        for j = s + width, s + 1, -1 do
            if t:byte(j) == 32 then
                brk = j
                break
            end
        end
        if brk then
            segs[#segs + 1] = { s, brk }
            s = brk + 1
        else
            segs[#segs + 1] = { s, s + width - 1 }
            s = s + width
        end
    end
    return segs
end

local function layout()
    if lines then return lines end
    lines, firstLine = {}, {}
    for pi, p in ipairs(doc.paras) do
        p.segs = p.segs or wrap(p.t)
        firstLine[pi] = #lines + 1
        local n = #p.segs
        for k = 1, n do
            local sg = p.segs[k]
            lines[#lines + 1] = { p = pi, s = sg[1], e = sg[2], last = (k == n) }
        end
    end
    return lines
end

local function pageCount()
    return math.max(1, math.ceil(#layout() / PAGE_H))
end

--- Zeile (1-basiert) und Spalte des Cursors.
local function lineOf(p, i)
    layout()
    local segs = doc.paras[p].segs
    local L = firstLine[p]
    for k = 1, #segs do
        if i <= segs[k][2] or k == #segs then
            return L + k - 1, i - segs[k][1] + 1
        end
    end
end

--- Die Stelle in Zeile L, die Spalte col am naechsten kommt.
local function posAt(L, col)
    local ls = layout()
    L = math.max(1, math.min(#ls, L))
    local ln = ls[L]
    local len = ln.e - ln.s + 1
    local maxCol = ln.last and len + 1 or math.max(1, len)
    col = math.max(1, math.min(maxCol, col))
    return ln.p, ln.s + col - 1
end

-- Zeilen der Ansicht: je Seite eine Kopfzeile und 21 Textzeilen.
local ROWS_PER_PAGE = PAGE_H + 1
local function rowOfLine(L)
    return math.floor((L - 1) / PAGE_H) * ROWS_PER_PAGE + (L - 1) % PAGE_H + 1
end
local function lineOfRow(r)
    local k = r % ROWS_PER_PAGE
    if k == 0 then return nil end
    return math.floor(r / ROWS_PER_PAGE) * PAGE_H + k
end

local function before(p1, i1, p2, i2)
    return p1 < p2 or (p1 == p2 and i1 < i2)
end

--- Die Markierung als (von-Absatz, von-Index, bis-Absatz, bis-Index), bis ausschliesslich.
local function selRange()
    if not anchor then return nil end
    local ap, ai = anchor[1], anchor[2]
    if ap == cp and ai == ci then return nil end
    if before(ap, ai, cp, ci) then return ap, ai, cp, ci end
    return cp, ci, ap, ai
end

-- ----------------------------------------------------------------------
-- Bearbeiten
-- ----------------------------------------------------------------------

local function deleteRange(p1, i1, p2, i2)
    local a, b = doc.paras[p1], doc.paras[p2]
    a.t = a.t:sub(1, i1 - 1) .. b.t:sub(i2)
    a.c = a.c:sub(1, i1 - 1) .. b.c:sub(i2)
    for k = p2, p1 + 1, -1 do
        table.remove(doc.paras, k)
    end
    touch(a)
    cp, ci = p1, i1
end

local function deleteSel()
    local p1, i1, p2, i2 = selRange()
    anchor = nil
    if p1 then
        deleteRange(p1, i1, p2, i2)
        return true
    end
    return false
end

--- Fuegt Absaetze { { t, c }, ... } am Cursor ein; der erste haengt am Cursor an.
local function insertRich(parts)
    deleteSel()
    if #parts == 0 then return end
    local p = doc.paras[cp]
    local tailT, tailC = p.t:sub(ci), p.c:sub(ci)
    p.t = p.t:sub(1, ci - 1) .. parts[1][1]
    p.c = p.c:sub(1, ci - 1) .. parts[1][2]
    touch(p)
    local last = cp
    for k = 2, #parts do
        last = cp + k - 1
        table.insert(doc.paras, last, { t = parts[k][1], c = parts[k][2] })
    end
    local lp = doc.paras[last]
    ci = #lp.t + 1
    lp.t, lp.c = lp.t .. tailT, lp.c .. tailC
    touch(lp)
    cp = last
end

local function cleanText(s)
    s = s:gsub("\r\n", "\n"):gsub("\r", "\n"):gsub("\t", "    ")
    s = s:gsub("[%z\1-\9\11-\31\127]", "")
    return s
end

local function splitLines(s)
    local out = {}
    local start = 1
    while true do
        local nl = s:find("\n", start, true)
        if not nl then
            out[#out + 1] = s:sub(start)
            break
        end
        out[#out + 1] = s:sub(start, nl - 1)
        start = nl + 1
    end
    return out
end

local function insertText(s, col)
    s = cleanText(s)
    local hc = hexOf(col or color)
    local parts = {}
    for _, line in ipairs(splitLines(s)) do
        parts[#parts + 1] = { line, rep(hc, #line) }
    end
    insertRich(parts)
end

local function recolor(col)
    local p1, i1, p2, i2 = selRange()
    if not p1 then return false end
    local hc = hexOf(col)
    for pi = p1, p2 do
        local p = doc.paras[pi]
        local a = (pi == p1) and i1 or 1
        local b = (pi == p2) and (i2 - 1) or #p.t
        if b >= a then
            p.c = p.c:sub(1, a - 1) .. rep(hc, b - a + 1) .. p.c:sub(b + 1)
            touch(p)
        end
    end
    return true
end

local function backspace()
    if deleteSel() then return end
    if ci > 1 then
        deleteRange(cp, ci - 1, cp, ci)
    elseif cp > 1 then
        local prev = doc.paras[cp - 1]
        deleteRange(cp - 1, #prev.t + 1, cp, 1)
    end
end

local function deleteForward()
    if deleteSel() then return end
    local p = doc.paras[cp]
    if ci <= #p.t then
        deleteRange(cp, ci, cp, ci + 1)
    elseif cp < #doc.paras then
        deleteRange(cp, ci, cp + 1, 1)
    end
end

-- ----------------------------------------------------------------------
-- Zahlen fuer die Statuszeile und den Druck
-- ----------------------------------------------------------------------

--- Der Druckplan: je Seite die Farben und ihre Textstuecke { x, y, text }.
-- Leerzeichen werden nie gedruckt - so ueberschreibt der Druck einer Farbe
-- nichts, was eine andere Farbe schon aufs Blatt gebracht hat.
local function makePlan()
    local ls = layout()
    local pages = pageCount()
    local plan = {}
    for pg = 1, pages do
        local runs, order = {}, {}
        for y = 1, PAGE_H do
            local ln = ls[(pg - 1) * PAGE_H + y]
            if ln then
                local p = doc.paras[ln.p]
                local len = math.min(ln.e - ln.s + 1, PAGE_W)
                local x = 1
                while x <= len do
                    local i = ln.s + x - 1
                    if p.t:byte(i) == 32 then
                        x = x + 1
                    else
                        local col = idxOf(p.c:sub(i, i))
                        local x2, lastInk = x, x
                        while x2 < len do
                            local j = ln.s + x2
                            if p.t:byte(j) == 32 then
                                x2 = x2 + 1
                            elseif idxOf(p.c:sub(j, j)) == col then
                                x2 = x2 + 1
                                lastInk = x2
                            else
                                break
                            end
                        end
                        local list = runs[col]
                        if not list then
                            list = {}
                            runs[col] = list
                            order[#order + 1] = col
                        end
                        list[#list + 1] = { x = x, y = y, text = p.t:sub(i, ln.s + lastInk - 1) }
                        x = lastInk + 1
                    end
                end
            end
        end
        table.sort(order, function(a, b) return RANK[a] < RANK[b] end)
        plan[pg] = { order = order, runs = runs }
    end
    return plan
end

local function getStats()
    if stats then return stats end
    local ls = layout()
    local chars, words = 0, 0
    for _, p in ipairs(doc.paras) do
        chars = chars + #p.t
        for _ in p.t:gmatch("%S+") do
            words = words + 1
        end
    end
    local plan = makePlan()
    local need, blank = {}, 0
    for _, page in ipairs(plan) do
        if #page.order == 0 then
            blank = blank + 1
        end
        for _, col in ipairs(page.order) do
            need[col] = (need[col] or 0) + 1
        end
    end
    stats = { chars = chars, words = words, lines = #ls, pages = #plan, need = need,
        blank = blank, plan = plan }
    return stats
end

-- ----------------------------------------------------------------------
-- Drucker und Vorrat
-- ----------------------------------------------------------------------

local supply = { printer = nil, inv = nil, paper = 0, dyes = {}, pPaper = nil, pInk = nil, fresh = true }
local printing = false

local function methodsOf(name)
    local ok, m = pcall(peripheral.getMethods, name)
    if not ok or type(m) ~= "table" then return {} end
    local has = {}
    for _, k in ipairs(m) do has[k] = true end
    return has
end

local function isInventory(name)
    local m = methodsOf(name)
    return m.list and m.pushItems and m.pullItems and m.size and true or false
end

local function setting(key)
    if settings and settings.get then
        local ok, v = pcall(settings.get, key)
        if ok and type(v) == "string" and v ~= "" then return v end
    end
    return nil
end

local function findPrinter()
    local pref = setting("word.printer")
    if pref and peripheral.getType(pref) == "printer" then return pref end
    for _, n in ipairs(peripheral.getNames()) do
        if peripheral.getType(n) == "printer" then return n end
    end
    return nil
end

local function countList(list)
    local paper, dyes = 0, {}
    if type(list) ~= "table" then return paper, dyes end
    for _, it in pairs(list) do
        if type(it) == "table" then
            if it.name == "minecraft:paper" then
                paper = paper + (it.count or 0)
            elseif it.name == "minecraft:dye" and type(it.damage) == "number" and it.damage >= 0
                and it.damage <= 15 then
                local col = 15 - it.damage
                dyes[col] = (dyes[col] or 0) + (it.count or 0)
            end
        end
    end
    return paper, dyes
end

--- Die Truhe mit dem meisten Papier und Farbstoff (oder die aus den Einstellungen).
local function findSupply(printerName)
    local pref = setting("word.supply")
    if pref and isInventory(pref) then return pref end
    local best, bestScore
    for _, n in ipairs(peripheral.getNames()) do
        if n ~= printerName and isInventory(n) then
            local ok, list = pcall(peripheral.call, n, "list")
            local score = 0
            if ok then
                local paper, dyes = countList(list)
                score = paper
                for _, k in pairs(dyes) do score = score + k end
            end
            if not best or score > bestScore then
                best, bestScore = n, score
            end
        end
    end
    return best
end

local function refreshSupplies()
    local pn = findPrinter()
    local s = { printer = pn, inv = nil, paper = 0, dyes = {}, pPaper = nil, pInk = nil }
    if pn then
        local ok1, paper = pcall(peripheral.call, pn, "getPaperLevel")
        local ok2, ink = pcall(peripheral.call, pn, "getInkLevel")
        s.pPaper = ok1 and paper or nil
        s.pInk = ok2 and ink or nil
        s.inv = findSupply(pn)
        if s.inv then
            local ok, list = pcall(peripheral.call, s.inv, "list")
            if ok then
                s.paper, s.dyes = countList(list)
            end
        end
    end
    supply = s
end

-- ----------------------------------------------------------------------
-- Zeichnen
-- ----------------------------------------------------------------------

local MENU = { "Datei", "Farbe", "Drucken", "Hilfe" }
local menuSpan = {}
local menuActive = nil
local message, messageWarn, messageUntil = nil, false, 0

local function setMessage(text, warn)
    message, messageWarn = text, warn and true or false
    messageUntil = os.clock() + 4
end

local function docName()
    if doc.path then return fs.getName(doc.path) end
    if doc.suggest then return fs.getName(doc.suggest) end
    return "Unbenannt"
end

local function drawMenuBar()
    local roomy = sw >= 42
    local segs = {}
    local x = 1
    for k, label in ipairs(MENU) do
        local item = roomy and (" " .. label .. " ") or (" " .. label)
        menuSpan[k] = { x, x + #item - 1 }
        local hi = (menuActive == k)
        segs[#segs + 1] = { item, hi and C.hiFg or C.barFg, hi and C.hiBg or C.barBg }
        x = x + #item
    end
    local free = sw - (x - 1)
    -- rechts: Dateiname und Schreibfarbe, so viel davon Platz hat
    local name = docName() .. (doc.dirty and "*" or "")
    local cname = COLOR_NAMES[color]
    local function variant(withName, withColorName)
        local parts = {}
        if withName then parts[#parts + 1] = { name .. " ", C.barFg, C.barBg } end
        if adv then
            parts[#parts + 1] = { "  ", "f", hexOf(color) }
            parts[#parts + 1] = { withColorName and (" " .. cname .. " ") or " ", C.barFg, C.barBg }
        elseif withColorName then
            parts[#parts + 1] = { "[" .. cname .. "] ", C.barFg, C.barBg }
        end
        return parts
    end
    local chosen = {}
    for _, v in ipairs({ variant(true, true), variant(true, false), variant(false, true), variant(false, false) }) do
        local n = 0
        for _, part in ipairs(v) do n = n + #part[1] end
        if n <= free - 1 then
            chosen = v
            break
        end
    end
    local n = 0
    for _, part in ipairs(chosen) do n = n + #part[1] end
    if free - n > 0 then segs[#segs + 1] = { rep(" ", free - n), C.barFg, C.barBg } end
    for _, part in ipairs(chosen) do segs[#segs + 1] = part end
    local text, fg, bg = {}, {}, {}
    for _, seg in ipairs(segs) do
        text[#text + 1] = seg[1]
        fg[#fg + 1] = rep(seg[2], #seg[1])
        bg[#bg + 1] = rep(seg[3], #seg[1])
    end
    local t = fit(table.concat(text), sw)
    local f = (fit(table.concat(fg), sw):gsub(" ", C.barFg))
    local b = (fit(table.concat(bg), sw):gsub(" ", C.barBg))
    blitAt(1, t, f, b)
end

local function drawRow(y, r, s1p, s1i, s2p, s2i)
    local pages = pageCount()
    local left = x0 - 1
    local right = sw - left - PAGE_W
    if r >= pages * ROWS_PER_PAGE then
        blitAt(y, rep(" ", sw), rep(C.headFg, sw), rep(C.outside, sw))
        return
    end
    local L = lineOfRow(r)
    if not L then
        local label = " Seite " .. (math.floor(r / ROWS_PER_PAGE) + 1) .. " "
        local mid = math.max(0, math.floor((PAGE_W - #label) / 2))
        local bar = fit(rep(" ", mid) .. label, PAGE_W)
        local text = rep(" ", left) .. bar .. rep(" ", math.max(0, right))
        blitAt(y, text:sub(1, sw), rep(C.headFg, sw), rep(C.headBg, sw))
        return
    end
    local ln = layout()[L]
    local t, fgs, bgs = {}, {}, {}
    if ln then
        local p = doc.paras[ln.p]
        for x = 1, PAGE_W do
            local i = ln.s + x - 1
            if i <= ln.e then
                local ch = p.t:sub(i, i)
                local cc = p.c:sub(i, i)
                local selected = s1p and not before(ln.p, i, s1p, s1i) and before(ln.p, i, s2p, s2i)
                t[x] = ch
                if adv then
                    fgs[x] = cc
                    if selected then
                        bgs[x] = (cc == C.sel) and C.selAlt or C.sel
                    elseif cc == "0" then
                        bgs[x] = C.whiteBg
                    else
                        bgs[x] = C.paper
                    end
                else
                    fgs[x] = selected and "0" or "f"
                    bgs[x] = selected and "f" or "0"
                end
            else
                t[x], fgs[x], bgs[x] = " ", "f", C.paper
            end
        end
    else
        for x = 1, PAGE_W do
            t[x], fgs[x], bgs[x] = " ", "f", C.paper
        end
    end
    local text = rep(" ", left) .. table.concat(t) .. rep(" ", math.max(0, right))
    local fg = rep(C.headFg, left) .. table.concat(fgs) .. rep(C.headFg, math.max(0, right))
    local bg = rep(C.outside, left) .. table.concat(bgs) .. rep(C.outside, math.max(0, right))
    blitAt(y, text:sub(1, sw), fg:sub(1, sw), bg:sub(1, sw))
end

local function number(n)
    -- Tausenderpunkt wie im Deutschen
    local s = tostring(math.floor(n))
    local out = s:reverse():gsub("(%d%d%d)", "%1."):reverse()
    if out:sub(1, 1) == "." then out = out:sub(2) end
    return out
end

local function drawSupplies(y)
    local st = getStats()
    local text, fg, bg = "", "", ""
    local function add(s, f)
        text = text .. s
        fg = fg .. rep(f or C.stFg, #s)
        bg = bg .. rep(C.stBg, #s)
    end
    local function swatch(col)
        if adv then
            text = text .. " "
            fg = fg .. "f"
            bg = bg .. hexOf(col)
        else
            add(COLOR_NAMES[col]:sub(1, 3))
        end
    end
    local colsUsed = {}
    for _, col in ipairs(ORDER) do
        if st.need[col] then colsUsed[#colsUsed + 1] = col end
    end
    if supply.fresh then
        add(" Suche Drucker ...")
    elseif not supply.printer then
        add(" Kein Drucker gefunden")
    elseif supply.inv then
        local paperNeed = st.pages
        local paperHave = supply.paper + (supply.pPaper or 0)
        add(" Papier " .. paperHave .. "/" .. paperNeed, paperHave < paperNeed and C.warn or nil)
        add("  Tinte")
        if #colsUsed == 0 then add(" -") end
        for _, col in ipairs(colsUsed) do
            local have = supply.dyes[col] or 0
            add(" ")
            swatch(col)
            add(have .. "/" .. st.need[col], have < st.need[col] and C.warn or nil)
        end
    else
        add(" Drucker: Papier " .. (supply.pPaper or 0) .. ", Tinte " .. (supply.pInk or 0) .. "  braucht")
        for _, col in ipairs(colsUsed) do
            add(" ")
            swatch(col)
            add(tostring(st.need[col]))
        end
    end
    if #text < sw then
        add(rep(" ", sw - #text))
    end
    blitAt(y, text:sub(1, sw), fg:sub(1, sw), bg:sub(1, sw))
end

local function drawStats(y)
    if message and os.clock() > messageUntil then message = nil end
    if message then
        local s = fit(" " .. message, sw)
        blitAt(y, s, rep(messageWarn and C.warn or C.stFg, sw), rep(C.stBg, sw))
        return
    end
    local st = getStats()
    local forms = {
        string.format(" Zeichen %s | Wörter %s | Zeilen %s | Seiten %s", number(st.chars),
            number(st.words), number(st.lines), number(st.pages)),
        string.format(" Zeichen %s  Wörter %s  Zeilen %s  Seiten %s", number(st.chars),
            number(st.words), number(st.lines), number(st.pages)),
        string.format(" Z %s W %s L %s S %s", number(st.chars), number(st.words), number(st.lines),
            number(st.pages)),
    }
    local s = forms[#forms]
    for _, f in ipairs(forms) do
        if #f <= sw then
            s = f
            break
        end
    end
    s = fit(s, sw)
    blitAt(y, s, rep(C.stFg, sw), rep(C.stBg, sw))
end

local function ensureVisible()
    local L = lineOf(cp, ci)
    local r = rowOfLine(L)
    if r - 1 >= 0 and r % ROWS_PER_PAGE == 1 and r - 1 < scroll then
        scroll = r - 1      -- die Kopfzeile der Seite mit zeigen
    end
    if r < scroll then scroll = r end
    if r >= scroll + viewH then scroll = r - viewH + 1 end
    local total = pageCount() * ROWS_PER_PAGE
    scroll = math.max(0, math.min(scroll, math.max(0, total - viewH)))
end

local function clampScroll()
    local total = pageCount() * ROWS_PER_PAGE
    scroll = math.max(0, math.min(scroll, math.max(0, total - viewH)))
end

local function redraw()
    term.setCursorBlink(false)
    drawMenuBar()
    local s1p, s1i, s2p, s2i = selRange()
    for y = viewTop, viewBottom do
        drawRow(y, scroll + y - viewTop, s1p, s1i, s2p, s2i)
    end
    if sh - 1 > viewBottom then drawSupplies(sh - 1) end
    if sh > viewBottom then drawStats(sh) end
    -- Cursor
    local L, col = lineOf(cp, ci)
    local r = rowOfLine(L)
    local y = viewTop + r - scroll
    if not menuActive and y >= viewTop and y <= viewBottom then
        local x = math.min(sw, x0 + col - 1)
        term.setCursorPos(x, y)
        if adv then
            term.setTextColor(color == 0 and colors.gray or 2 ^ color)
        else
            term.setTextColor(colors.black)
        end
        term.setCursorBlink(true)
    end
end

-- ----------------------------------------------------------------------
-- Eingabezeile, Rueckfragen, Fenster
-- ----------------------------------------------------------------------

local function statusLine(text, warn)
    blitAt(sh, fit(" " .. text, sw), rep(warn and C.warn or C.stFg, sw), rep(C.stBg, sw))
end

local function ask(label, default)
    term.setCursorBlink(false)
    statusLine("")
    term.setCursorPos(2, sh)
    if adv then
        term.setTextColor(colors.black)
        term.setBackgroundColor(colors.lightGray)
    else
        term.setTextColor(colors.black)
        term.setBackgroundColor(colors.white)
    end
    term.write(label)
    local complete
    if fs.complete then
        local dir = shell and shell.dir() or ""
        complete = function(text) return fs.complete(text, dir, true, true) end
    end
    local ok, result = pcall(read, nil, nil, complete, default)
    term.setCursorBlink(false)
    if not ok then
        if tostring(result):find("Terminated") then return nil end
        error(result, 0)
    end
    if result == nil or result == "" then return nil end
    return result
end

--- Wartet auf eine der Tasten (Buchstaben, klein) oder Enter; Strg bricht ab.
local function confirm(text, choices, default)
    statusLine(text)
    while true do
        local e, p1 = os.pullEventRaw()
        if e == "char" then
            local c = p1:lower()
            for _, k in ipairs(choices) do
                if c == k then return k end
            end
        elseif e == "key" then
            if (p1 == keys.enter or p1 == keys.numPadEnter) and default then return default end
            if p1 == keys.leftCtrl or p1 == keys.rightCtrl then return nil end
        elseif e == "terminate" then
            return nil
        end
    end
end

--- Ein Kasten mit Zeilen { text, fg?, bg?, optional? }; gibt Breite, Hoehe, links,
-- oben zurueck. Zu lange Zeilen werden umbrochen; passt der Kasten nicht auf den
-- Bildschirm, fallen die optionalen Zeilen weg.
local function drawBox(rows, width, top)
    width = math.min(sw, width)
    local function expand(keepOptional)
        local out = {}
        for _, entry in ipairs(rows) do
            if keepOptional or not entry.optional then
                local text = entry.text or ""
                if #text > width - 2 and not entry.bg then
                    for _, sg in ipairs(wrap(text, width - 2)) do
                        out[#out + 1] = { text = text:sub(sg[1], sg[2]), fg = entry.fg }
                    end
                else
                    out[#out + 1] = entry
                end
            end
        end
        return out
    end
    local all = expand(true)
    if #all + 2 > sh then all = expand(false) end
    rows = all
    local height = #rows + 2
    local left = math.max(1, math.floor((sw - width) / 2) + 1)
    top = top or math.max(1, math.floor((sh - height) / 2) + 1)
    for k = 0, height - 1 do
        local text, fg, bg
        if k == 0 or k == height - 1 then
            text, fg, bg = rep(" ", width), rep(C.popFg, width), rep(C.popDim, width)
        else
            local entry = rows[k]
            text = fit(" " .. (entry.text or ""), width)
            fg = entry.fg or rep(C.popFg, width)
            bg = entry.bg or rep(C.popBg, width)
            fg = fit(fg, width):gsub(" ", C.popFg)
            bg = fit(bg, width):gsub(" ", C.popBg)
        end
        term.setCursorPos(left, top + k)
        term.blit(text, fg, bg)
    end
    return width, height, left, top
end

--- Menue zum Aufklappen. Gibt den Eintrag zurueck, "left"/"right" zum Wechseln
-- des Menues oder nil.
local function dropdown(items, x, sel)
    sel = sel or 1
    local width = 0
    local showKeys = true
    for _, it in ipairs(items) do
        width = math.max(width, #it[1] + (it[2] ~= "" and #it[2] + 3 or 0) + 2)
    end
    if x + width - 1 > sw then
        width = 0
        showKeys = false
        for _, it in ipairs(items) do width = math.max(width, #it[1] + 2) end
    end
    x = math.max(1, math.min(x, sw - width + 1))
    while true do
        for k, it in ipairs(items) do
            local label = " " .. it[1]
            if showKeys and it[2] ~= "" then
                label = fit(label, width - #it[2] - 1) .. it[2] .. " "
            end
            label = fit(label, width)
            local hi = (k == sel)
            term.setCursorPos(x, 1 + k)
            term.blit(label, rep(hi and C.hiFg or C.popFg, width), rep(hi and C.hiBg or C.popBg, width))
        end
        local e, p1, p2, p3 = os.pullEventRaw()
        if e == "key" then
            if p1 == keys.up then
                sel = (sel - 2) % #items + 1
            elseif p1 == keys.down then
                sel = sel % #items + 1
            elseif p1 == keys.enter or p1 == keys.numPadEnter then
                return items[sel][3]
            elseif p1 == keys.left then
                return "left"
            elseif p1 == keys.right then
                return "right"
            elseif p1 == keys.leftCtrl or p1 == keys.rightCtrl then
                return nil
            end
        elseif e == "mouse_click" or e == "monitor_touch" then
            local mx, my = p2, p3
            if mx >= x and mx < x + width and my >= 2 and my <= 1 + #items then
                return items[my - 1][3]
            end
            return nil
        elseif e == "terminate" then
            return nil
        end
    end
end

local function colorPicker()
    local cellW = adv and 12 or 10
    local width = cellW * 2 + 2
    local sel = color
    while true do
        local rows = { { text = "Farbe wählen" } }
        for r = 0, 7 do
            local text, fg, bg = " ", C.popFg, C.popBg
            for cIdx = 0, 1 do
                local col = cIdx * 8 + r
                local hi = (col == sel)
                local mark = hi and ">" or " "
                local name = COLOR_NAMES[col]
                local cell
                if adv then
                    cell = mark .. "  " .. " " .. fit(name, cellW - 4)
                    fg = fg .. rep(hi and C.hiFg or C.popFg, 1) .. "ff" .. rep(hi and C.hiFg or C.popFg, cellW - 3)
                    bg = bg .. rep(hi and C.hiBg or C.popBg, 1) .. rep(hexOf(col), 2) .. rep(hi and C.hiBg or C.popBg, cellW - 3)
                else
                    cell = mark .. fit(name, cellW - 1)
                    fg = fg .. rep(hi and C.hiFg or C.popFg, cellW)
                    bg = bg .. rep(hi and C.hiBg or C.popBg, cellW)
                end
                text = text .. cell
            end
            rows[#rows + 1] = { text = text:sub(2), fg = fg, bg = bg }
        end
        rows[#rows + 1] = { text = "Enter: wählen  Strg: zurück" }
        local _, _, left, top = drawBox(rows, width)
        local e, p1, p2, p3 = os.pullEventRaw()
        if e == "key" then
            if p1 == keys.up then
                sel = (sel % 8 == 0) and sel + 7 or sel - 1
            elseif p1 == keys.down then
                sel = (sel % 8 == 7) and sel - 7 or sel + 1
            elseif p1 == keys.left or p1 == keys.right then
                sel = (sel + 8) % 16
            elseif p1 == keys.enter or p1 == keys.numPadEnter then
                return sel
            elseif p1 == keys.leftCtrl or p1 == keys.rightCtrl then
                return nil
            end
        elseif e == "mouse_click" or e == "monitor_touch" then
            local mx, my = p2, p3
            local r = my - top - 2
            local cIdx = math.floor((mx - left - 1) / cellW)
            if r >= 0 and r <= 7 and cIdx >= 0 and cIdx <= 1 then
                return cIdx * 8 + r
            end
            return nil
        elseif e == "terminate" then
            return nil
        end
    end
end

--- Ein Hinweis im Kasten; wartet auf eine Taste.
local function alertBox(title, text)
    term.setCursorBlink(false)
    local width = math.min(sw, math.max(#title + 2, math.min(#text + 2, 42)))
    drawBox({ { text = title }, { text = text, fg = rep(C.warn, sw) }, { text = "- beliebige Taste -" } }, width)
    while true do
        local e = os.pullEventRaw()
        if e == "key" or e == "mouse_click" or e == "monitor_touch" or e == "terminate" then return end
    end
end

--- Eine Aufforderung im Kasten; Enter = true, Strg = false.
local function promptBox(text, hint)
    hint = hint or "Enter = weiter, Strg = Abbruch"
    redraw()
    term.setCursorBlink(false)
    local width = math.min(sw, math.max(#hint + 2, math.min(#text + 2, 44)))
    drawBox({ { text = text }, { text = "", optional = true }, { text = hint } }, width)
    local result = false
    while true do
        local e, p1 = os.pullEventRaw()
        if e == "key" then
            if p1 == keys.enter or p1 == keys.numPadEnter then
                result = true
                break
            end
            if p1 == keys.leftCtrl or p1 == keys.rightCtrl then break end
        elseif e == "terminate" then
            break
        end
    end
    redraw()
    term.setCursorBlink(false)
    return result
end

local HELP = {
    "word - Textverarbeitung",
    "",
    "Strg          Menü öffnen / schließen",
    "Strg+S  Speichern      Strg+O  Öffnen",
    "Strg+N  Neu            Strg+I  Importieren",
    "Strg+P  Drucken        Strg+F  Farbe",
    "Strg+A  Alles markieren  Strg+Q  Beenden",
    "Umschalt+Pfeile  markieren",
    "Strg+Pfeile  wortweise   Pos1/Ende  Zeile",
    "Maus: klicken, ziehen, scrollen",
    "",
    "Eine Farbe gilt fürs Weiterschreiben, mit",
    "Markierung auch für den markierten Text.",
    "Gedruckt wird Farbe für Farbe: erst alles",
    "Schwarze, dann Rot, Blau ... Je Farbe und",
    "Seite ein Farbstoff. Papier und Farbstoffe",
    "holt word aus einer Truhe, die wie der",
    "Drucker am Computer hängt (Plethora).",
}

local function showHelp()
    term.setCursorBlink(false)
    local rows = {}
    local width = 0
    for _, l in ipairs(HELP) do width = math.max(width, #l + 2) end
    for k = 1, #HELP do rows[#rows + 1] = { text = HELP[k], optional = (k >= 11) } end
    rows[#rows + 1] = { text = "- beliebige Taste -" }
    drawBox(rows, math.min(sw, width), 1)
    while true do
        local e = os.pullEventRaw()
        if e == "key" or e == "mouse_click" or e == "monitor_touch" or e == "terminate" then return end
    end
end

-- ----------------------------------------------------------------------
-- Dateien
-- ----------------------------------------------------------------------

local function readFile(path)
    local f = fs.open(path, "r")
    if not f then return nil end
    local s = f.readAll() or ""
    f.close()
    return s
end

local function parseDoc(s)
    if not s:find(FORMAT, 1, true) then return nil end
    local ok, data = pcall(textutils.unserialize, s)
    if not ok or type(data) ~= "table" or data.format ~= FORMAT or type(data.paras) ~= "table" then
        return nil
    end
    local parts = {}
    for _, p in ipairs(data.paras) do
        if type(p) == "table" then
            local t = type(p[1]) == "string" and cleanText(p[1]):gsub("\n", " ") or ""
            local c = type(p[2]) == "string" and p[2]:gsub("[^0-9a-f]", "f") or ""
            if #c < #t then c = c .. rep("f", #t - #c) end
            parts[#parts + 1] = { t, c:sub(1, #t) }
        end
    end
    if #parts == 0 then parts[1] = { "", "" } end
    return parts
end

local function textToParts(s, col)
    local hc = hexOf(col or BLACK)
    local parts = {}
    for _, line in ipairs(splitLines(cleanText(s))) do
        parts[#parts + 1] = { line, rep(hc, #line) }
    end
    return parts
end

local function setDocument(parts, path, suggest)
    doc = { paras = {}, path = path, suggest = suggest, dirty = false }
    for _, p in ipairs(parts) do
        doc.paras[#doc.paras + 1] = { t = p[1], c = p[2] }
    end
    if #doc.paras == 0 then doc.paras[1] = { t = "", c = "" } end
    cp, ci, anchor, goalCol, scroll = 1, 1, nil, nil, 0
    invalidate()
end

local function withExt(path)
    if not fs.getName(path):find("%.") then return path .. EXT end
    return path
end

local function resolve(path)
    if shell and shell.resolve then return shell.resolve(path) end
    return path
end

local function saveTo(path)
    local out = { format = FORMAT, version = 1, paras = {} }
    for k, p in ipairs(doc.paras) do out.paras[k] = { p.t, p.c } end
    local ok, data = pcall(textutils.serialize, out)
    if not ok then return false, tostring(data) end
    if fs.isReadOnly(path) then return false, "schreibgeschützt" end
    local f = fs.open(path, "w")
    if not f then return false, "lässt sich nicht anlegen" end
    local okW, err = pcall(f.write, data)
    f.close()
    if not okW then return false, tostring(err) end
    doc.path, doc.dirty = path, false
    return true
end

local function saveAs()
    local default = doc.path or doc.suggest or ""
    if default ~= "" and shell and shell.dir then
        local dir = shell.dir()
        if dir ~= "" and default:sub(1, #dir + 1) == dir .. "/" then default = default:sub(#dir + 2) end
    end
    local name = ask("Speichern als: ", default)
    if not name then return false end
    local path = withExt(resolve(name))
    if fs.isDir(path) then
        setMessage("Das ist ein Ordner.", true)
        return false
    end
    if fs.exists(path) and path ~= doc.path then
        local existing = readFile(path) or ""
        local what = parseDoc(existing) and "Datei existiert" or "Datei existiert (kein word-Dokument)"
        if confirm(what .. ". Überschreiben? (J/N)", { "j", "n" }) ~= "j" then return false end
    end
    local ok, err = saveTo(path)
    if ok then
        setMessage("Gespeichert: " .. fs.getName(path))
    else
        setMessage("Nicht gespeichert: " .. err, true)
    end
    return ok
end

local function save()
    if not doc.path then return saveAs() end
    local ok, err = saveTo(doc.path)
    if ok then
        setMessage("Gespeichert: " .. fs.getName(doc.path))
    else
        setMessage("Nicht gespeichert: " .. err, true)
    end
    return ok
end

--- Bei Aenderungen nachfragen. true heisst: weitermachen.
local function offerSave()
    if not doc.dirty then return true end
    local a = confirm("Änderungen speichern? (J/N, Strg: zurück)", { "j", "n" })
    if a == "j" then return save() end
    return a == "n"
end

local function loadPath(path)
    if not fs.exists(path) then
        setDocument({ { "", "" } }, withExt(path), nil)
        setMessage("Neues Dokument: " .. fs.getName(withExt(path)))
        return true
    end
    if fs.isDir(path) then
        setMessage("Das ist ein Ordner.", true)
        return false
    end
    local s = readFile(path)
    if not s then
        setMessage("Lässt sich nicht lesen.", true)
        return false
    end
    local parts = parseDoc(s)
    if parts then
        setDocument(parts, path, nil)
        setMessage("Geöffnet: " .. fs.getName(path))
    else
        local base = path:gsub("%.[^./]*$", "")
        setDocument(textToParts(s, BLACK), nil, base .. EXT)
        setMessage("Als Text geöffnet - Speichern legt " .. fs.getName(base .. EXT) .. " an.")
    end
    return true
end

local function openFile()
    if not offerSave() then return end
    local name = ask("Öffnen: ")
    if not name then return end
    local path = resolve(name)
    if not fs.exists(path) and fs.exists(path .. EXT) then path = path .. EXT end
    if not fs.exists(path) then
        setMessage("Nicht gefunden: " .. name, true)
        return
    end
    loadPath(path)
end

local function importFile()
    local name = ask("Importieren: ")
    if not name then return end
    local path = resolve(name)
    if not fs.exists(path) or fs.isDir(path) then
        setMessage("Nicht gefunden: " .. name, true)
        return
    end
    if fs.getSize(path) > MAX_IMPORT then
        setMessage("Zu groß zum Importieren.", true)
        return
    end
    local s = readFile(path)
    if not s then
        setMessage("Lässt sich nicht lesen.", true)
        return
    end
    local parts = parseDoc(s) or textToParts(s, color)
    insertRich(parts)
    setMessage("Importiert: " .. fs.getName(path))
end

local function newDoc()
    if not offerSave() then return end
    setDocument({ { "", "" } }, nil, nil)
end

-- ----------------------------------------------------------------------
-- Drucken
-- ----------------------------------------------------------------------

local function printTitle(pg, pages)
    local base = docName():gsub("%.[^.]*$", "")
    if pages > 1 then return base .. " (" .. pg .. "/" .. pages .. ")" end
    return base
end

local function progress(text)
    statusLine(text)
end

local function writeRuns(P, runs)
    for _, run in ipairs(runs or {}) do
        P.setCursorPos(run.x, run.y)
        P.write(run.text)
    end
end

--- Die Farben einer Seite in Druckreihenfolge. Eine leere Seite bekommt eine
-- Tinte, damit sie trotzdem als Blatt herauskommt.
local function pageColors(page, blankInk)
    if #page.order == 0 then return { blankInk } end
    return page.order
end

--- Die erste Farbe (in Druckreihenfolge), die auf den Seiten vorkommt - oder nil.
local function firstColor(plan, first, last)
    for _, col in ipairs(ORDER) do
        for p = first, last do
            for _, c in ipairs(plan[p].order) do
                if c == col then return col end
            end
        end
    end
    return nil
end

--- Die Druckschritte fuer die Seiten first..last: erst alles Schwarze, dann
-- Rot, Blau und so weiter - jede Farbe ueber alle Seiten, auf denen sie vorkommt.
-- Jeder Schritt: { col, page, first (leeres Blatt), last (Seite danach fertig) }.
local function schedule(plan, first, last, blankInk)
    local steps = {}
    for _, col in ipairs(ORDER) do
        for p = first, last do
            local cols = pageColors(plan[p], blankInk)
            for k, c in ipairs(cols) do
                if c == col then
                    steps[#steps + 1] = { col = col, page = p, first = (k == 1), last = (k == #cols) }
                end
            end
        end
    end
    return steps
end

--- Druck mit Truhe: word holt Tinte und Papier selbst und legt die Seiten fuer
-- jede weitere Farbe wieder ein. Zwischen den Farben warten die Seiten in der
-- Truhe; sind es mehr, als dort Platz haben, geht es in Stapeln. Die fertigen
-- Seiten bleiben im Ausgabefach, bis es voll ist, dann kommen sie in die Truhe.
local function printAuto(plan, pn, invName)
    local P = peripheral.wrap(pn)
    local I = peripheral.wrap(invName)
    local size = I.size()
    local function fail(err)
        local s = tostring(err)
        if s:find("does not exist", 1, true) then
            return "Die Truhe erreicht den Drucker nicht - beide müssen direkt am Computer oder im selben Netzwerk hängen."
        end
        return s
    end
    local function pull(fromSlot, limit, toSlot)   -- Drucker -> Truhe
        local ok, n = pcall(I.pullItems, pn, fromSlot, limit, toSlot)
        if not ok then error(fail(n), 0) end
        return n or 0
    end
    local function push(fromSlot, limit, toSlot)   -- Truhe -> Drucker
        local ok, n = pcall(I.pushItems, pn, fromSlot, limit, toSlot)
        if not ok then error(fail(n), 0) end
        return n or 0
    end
    local function waitFor(text)
        if not promptBox(text) then error("Abgebrochen.", 0) end
    end
    local function waitRoom()
        waitFor("Die Truhe ist voll - bitte Platz schaffen.")
    end
    local function freeSlots(l)
        local n = 0
        for s = 1, size do
            if not l[s] then n = n + 1 end
        end
        return n
    end

    -- Drucker leeren: Tinte (1) und Papier (2-7) lassen sich am Fuellstand pruefen ...
    progress("Drucker wird geleert ...")
    for s = 1, 7 do pull(s, 64) end
    while (P.getInkLevel() or 0) > 0 or (P.getPaperLevel() or 0) > 0 do
        waitRoom()
        for s = 1, 7 do pull(s, 64) end
    end
    -- ... das Ausgabefach (8-13) nicht. Jeder Platz dort haelt hoechstens eine Seite:
    -- Kommt nichts, obwohl die Truhe Platz hat, ist er leer. Ohne Platz kann word das
    -- nicht wissen - und eine fremde Seite darf dort nicht liegen bleiben, sonst
    -- hielte word sie spaeter fuer eine eigene.
    for s = 8, 13 do
        while pull(s, 1) == 0 and freeSlots(I.list()) == 0 do
            waitRoom()
        end
    end

    local inkColor, inkCount, tray = nil, 0, 0
    local function loadInk(col)
        if inkColor == col and inkCount > 0 then return end
        while (P.getInkLevel() or 0) > 0 do
            if pull(1, 64) == 0 then waitRoom() end
        end
        inkColor, inkCount = nil, 0
        while true do
            for s, it in pairs(I.list()) do
                if it.name == "minecraft:dye" and it.damage == 15 - col then
                    local n = push(s, 64, 1)
                    if n > 0 then
                        inkColor, inkCount = col, n
                        return
                    end
                end
            end
            waitFor(DYE_NAMES[col] .. " fehlt in der Truhe - bitte nachlegen.")
        end
    end
    local function loadPaper()
        while true do
            for s, it in pairs(I.list()) do
                if it.name == "minecraft:paper" and push(s, 1, 2) == 1 then return end
            end
            waitFor("Kein Papier mehr in der Truhe - bitte nachlegen.")
        end
    end
    local function anyInk()
        local _, dyes = countList(I.list())
        if dyes[BLACK] then return BLACK end
        for _, col in ipairs(ORDER) do
            if dyes[col] then return col end
        end
        return BLACK
    end
    --- Eine Seite aus dem Ausgabefach in die Truhe; gibt ihren Platz dort zurueck.
    local function stashPage(fromSlot)
        while true do
            local before = I.list()
            local free
            for s = 1, size do
                if not before[s] then
                    free = s
                    break
                end
            end
            if free and pull(fromSlot, 1, free) == 1 then return free end
            -- manche Behaelter nehmen nicht jeden Platz: dann irgendwohin und nachsehen
            if pull(fromSlot, 1) == 1 then
                for s, it in pairs(I.list()) do
                    local b = before[s]
                    if it.name == "computercraft:printout" and (not b or b.name ~= it.name or b.count ~= it.count) then
                        return s
                    end
                end
                error("Die Seite ist in der Truhe nicht wiederzufinden.", 0)
            end
            waitRoom()
        end
    end
    local function flushTray()
        for s = 8, 7 + tray do
            while pull(s, 1) ~= 1 do waitRoom() end
        end
        tray = 0
    end

    local pagesDone, first = 0, 1
    while first <= #plan do
        -- so viele Seiten auf einmal, wie zwischen den Farben in der Truhe warten koennen
        local batch = math.max(1, freeSlots(I.list()) - 6)
        local last = math.min(#plan, first + batch - 1)
        local blankInk = firstColor(plan, first, last) or anyInk()
        local steps = schedule(plan, first, last, blankInk)
        local stash = {}
        for n, step in ipairs(steps) do
            local p, col = step.page, step.col
            progress(string.format("%s: Seite %d/%d (%d/%d)", COLOR_NAMES[col], p, #plan, n, #steps))
            loadInk(col)
            if step.first then
                loadPaper()
            else
                if push(stash[p], 1, 2) ~= 1 then
                    error("Seite " .. p .. " lässt sich nicht wieder einlegen.", 0)
                end
                stash[p] = nil
            end
            if tray >= 6 then flushTray() end
            if not P.newPage() then
                -- Tinte doch alle? Einmal nachlegen und noch einmal.
                if (P.getInkLevel() or 0) < 1 then
                    inkCount = 0
                    loadInk(col)
                end
                if not P.newPage() then
                    error("Der Drucker nimmt kein Blatt an.", 0)
                end
            end
            inkCount = inkCount - 1
            P.setPageTitle(printTitle(p, #plan))
            writeRuns(P, plan[p].runs[col])
            if not P.endPage() then
                error("Das Ausgabefach des Druckers ist voll.", 0)
            end
            if step.last then
                tray = tray + 1
                pagesDone = pagesDone + 1
            else
                stash[p] = stashPage(8 + tray)
            end
        end
        first = last + 1
    end
    return pagesDone, tray
end

--- Druck ohne Truhe: word sagt, was einzulegen ist, und wartet auf Enter.
local function printManual(plan, pn)
    local P = peripheral.wrap(pn)
    local function waitUser(text)
        if not promptBox(text) then error("Abgebrochen.", 0) end
    end
    local steps = schedule(plan, 1, #plan, firstColor(plan, 1, #plan) or BLACK)
    local inkColor
    local loose = false        -- liegt gerade eine einzelne Seite im Papierfach?
    local done = 0
    for n, step in ipairs(steps) do
        local p, col = step.page, step.col
        if inkColor ~= col then
            waitUser(DYE_NAMES[col] .. " ins Tintenfach legen (die alte Tinte heraus).")
            inkColor = col
        end
        if not step.first then
            waitUser("Seite " .. p .. " aus dem Ausgabefach als einziges Blatt ins Papierfach legen.")
            loose = true
        elseif loose then
            waitUser("Für Seite " .. p .. " wieder leeres Papier ins Papierfach legen.")
            loose = false
        end
        while not P.newPage() do
            if (P.getInkLevel() or 0) < 1 then
                waitUser("Tinte leer: " .. DYE_NAMES[col] .. " nachlegen.")
            elseif (P.getPaperLevel() or 0) < 1 then
                waitUser("Kein Papier im Drucker.")
            else
                waitUser("Ausgabefach voll - bitte leeren.")
            end
        end
        progress(string.format("%s: Seite %d/%d (%d/%d)", COLOR_NAMES[col], p, #plan, n, #steps))
        P.setPageTitle(printTitle(p, #plan))
        writeRuns(P, plan[p].runs[col])
        while not P.endPage() do
            waitUser("Ausgabefach voll - bitte leeren.")
        end
        if step.last then done = done + 1 end
    end
    return done
end

local function printDocument()
    local st = getStats()
    if st.chars == 0 then
        setMessage("Nichts zu drucken.", true)
        return
    end
    progress("Suche Drucker ...")
    refreshSupplies()
    local pn = supply.printer
    if not pn then
        setMessage("Kein Drucker gefunden.", true)
        return
    end
    local plan = st.plan
    local passes = 0
    for _, page in ipairs(plan) do passes = passes + math.max(1, #page.order) end
    local rows = {}
    rows[#rows + 1] = { text = string.format("Drucken: %d Seite%s, %d %s", #plan,
        #plan == 1 and "" or "n", passes, passes == 1 and "Durchgang" or "Durchgänge") }
    local missing = {}
    if supply.inv then
        local have = supply.paper + (supply.pPaper or 0)
        local short = have < #plan
        rows[#rows + 1] = { text = string.format("Papier: %d (vorhanden %d)", #plan, have),
            fg = short and rep(C.warn, sw) or nil }
        if short then missing[#missing + 1] = (#plan - have) .. " Papier" end
    else
        rows[#rows + 1] = { text = string.format("Papier: %d (im Drucker %d)", #plan, supply.pPaper or 0) }
    end
    for _, col in ipairs(ORDER) do
        local need = st.need[col]
        if need then
            local line = string.format("%s: %d", DYE_NAMES[col], need)
            local warn = false
            if supply.inv then
                local have = supply.dyes[col] or 0
                line = line .. string.format(" (Truhe %d)", have)
                if have < need then
                    warn = true
                    missing[#missing + 1] = (need - have) .. " " .. DYE_NAMES[col]
                end
            end
            rows[#rows + 1] = { text = line, fg = warn and rep(C.warn, sw) or nil }
        end
    end
    if st.blank > 0 then
        rows[#rows + 1] = { text = string.format("Leere Seiten: %d (je 1 Farbstoff)", st.blank) }
    end
    rows[#rows + 1] = { text = "", optional = true }
    rows[#rows + 1] = { text = "Erst alles Schwarze, dann Rot, Blau und die übrigen Farben.", optional = true }
    if supply.inv then
        rows[#rows + 1] = { text = "Papier und Tinte kommen aus der Truhe; der Drucker wird vorher dorthin geleert.",
            optional = true }
    else
        rows[#rows + 1] = { text = "Keine Truhe mit Plethora gefunden: word sagt, was einzulegen ist.",
            optional = true }
    end
    if #missing > 0 then
        rows[#rows + 1] = { text = "Es fehlt: " .. table.concat(missing, ", "), fg = rep(C.warn, sw) }
    end
    rows[#rows + 1] = { text = "Enter: drucken   Strg: zurück" }
    local width = 0
    for _, r in ipairs(rows) do width = math.max(width, #r.text + 2) end
    redraw()
    term.setCursorBlink(false)
    drawBox(rows, math.min(sw, width, 48))
    local go = false
    while true do
        local e, p1 = os.pullEventRaw()
        if e == "key" then
            if p1 == keys.enter or p1 == keys.numPadEnter then go = true break end
            if p1 == keys.leftCtrl or p1 == keys.rightCtrl then break end
        elseif e == "mouse_click" or e == "monitor_touch" or e == "terminate" then
            break
        end
    end
    if not go then return end
    redraw()
    printing = true
    local ok, a, b = pcall(function()
        if supply.inv then return printAuto(plan, pn, supply.inv) end
        return printManual(plan, pn)
    end)
    printing = false
    os.queueEvent("word_refresh")
    if ok then
        if supply.inv then
            local inTray = b or 0
            local inChest = (a or 0) - inTray
            setMessage(string.format("Gedruckt: %d Seite%s - %d im Drucker, %d in der Truhe.", a,
                a == 1 and "" or "n", inTray, inChest))
        else
            setMessage(string.format("Gedruckt: %d Seite%s.", a, a == 1 and "" or "n"))
        end
    else
        redraw()
        alertBox("Druck abgebrochen", tostring(a))
        setMessage("Druck abgebrochen.", true)
    end
end

-- ----------------------------------------------------------------------
-- Bewegen
-- ----------------------------------------------------------------------

local function moveTo(p, i, extend)
    if extend then
        if not anchor then anchor = { cp, ci } end
    else
        anchor = nil
    end
    cp, ci = p, i
end

local function wordLeft()
    local p = doc.paras[cp]
    if ci == 1 then
        if cp > 1 then return cp - 1, #doc.paras[cp - 1].t + 1 end
        return cp, ci
    end
    local i = ci - 1
    while i > 1 and p.t:sub(i, i) == " " do i = i - 1 end
    while i > 1 and p.t:sub(i - 1, i - 1) ~= " " do i = i - 1 end
    return cp, i
end

local function wordRight()
    local p = doc.paras[cp]
    if ci > #p.t then
        if cp < #doc.paras then return cp + 1, 1 end
        return cp, ci
    end
    local i = ci
    while i <= #p.t and p.t:sub(i, i) ~= " " do i = i + 1 end
    while i <= #p.t and p.t:sub(i, i) == " " do i = i + 1 end
    return cp, i
end

local function screenPos(mx, my)
    -- Stelle zu einem Mausklick in der Ansicht
    local r = scroll + my - viewTop
    local total = pageCount() * ROWS_PER_PAGE
    if r >= total then r = total - 1 end
    local L = lineOfRow(r)
    if not L then L = lineOfRow(r + 1) end
    local ls = layout()
    if not L or L > #ls then
        L = #ls
        return posAt(L, PAGE_W + 1)
    end
    return posAt(L, mx - x0 + 1)
end

-- ----------------------------------------------------------------------
-- Menue
-- ----------------------------------------------------------------------

local FILE_ITEMS = {
    { "Neu", "Strg+N", "new" },
    { "Öffnen...", "Strg+O", "open" },
    { "Speichern", "Strg+S", "save" },
    { "Speichern unter...", "", "saveas" },
    { "Importieren...", "Strg+I", "import" },
    { "Beenden", "Strg+Q", "quit" },
}

local running = true

local function quit()
    if offerSave() then running = false end
end

local function chooseColor()
    redraw()
    local col = colorPicker()
    if col then
        color = col
        if recolor(col) then setMessage("Markierung: " .. COLOR_NAMES[col]) end
    end
end

local function runAction(action)
    if action == "new" then newDoc()
    elseif action == "open" then openFile()
    elseif action == "save" then save()
    elseif action == "saveas" then saveAs()
    elseif action == "import" then importFile()
    elseif action == "quit" then quit()
    elseif action == "color" then chooseColor()
    elseif action == "print" then printDocument()
    elseif action == "help" then showHelp()
    end
end

--- Menueleiste bedienen; k ist der Eintrag, mit dem es losgeht.
local function menuMode(k, open)
    menuActive = k
    while running do
        redraw()
        if open then
            local action
            if menuActive == 1 then
                action = dropdown(FILE_ITEMS, menuSpan[1][1])
            elseif menuActive == 2 then
                action = "color"
            elseif menuActive == 3 then
                action = "print"
            else
                action = "help"
            end
            if action == "left" then
                menuActive = (menuActive - 2) % #MENU + 1
                open = menuActive == 1
            elseif action == "right" then
                menuActive = menuActive % #MENU + 1
                open = menuActive == 1
            else
                menuActive = nil
                if action then runAction(action) end
                return
            end
        else
            local e, p1, p2, p3 = os.pullEventRaw()
            if e == "key" then
                if p1 == keys.left then
                    menuActive = (menuActive - 2) % #MENU + 1
                elseif p1 == keys.right then
                    menuActive = menuActive % #MENU + 1
                elseif p1 == keys.enter or p1 == keys.numPadEnter or p1 == keys.down then
                    open = true
                elseif p1 == keys.leftCtrl or p1 == keys.rightCtrl then
                    menuActive = nil
                    return
                end
            elseif e == "mouse_click" or e == "monitor_touch" then
                menuActive = nil
                if p3 == 1 then
                    for j, span in ipairs(menuSpan) do
                        if p2 >= span[1] and p2 <= span[2] then
                            menuActive = j
                            open = true
                        end
                    end
                end
                if not menuActive then return end
            elseif e == "terminate" then
                menuActive = nil
                return
            end
        end
    end
    menuActive = nil
end

-- ----------------------------------------------------------------------
-- Hauptschleife
-- ----------------------------------------------------------------------

local ctrl, shift, alt, ctrlUsed = false, false, false, false
local dragging = false

--- Nach Rueckfragen und Fenstern: deren Loslass-Ereignisse kamen hier nie an.
local function resetMods()
    ctrl, shift, alt, ctrlUsed = false, false, false, false
end

local function shortcut(k)
    if k == keys.s then save()
    elseif k == keys.o then openFile()
    elseif k == keys.n then newDoc()
    elseif k == keys.i then importFile()
    elseif k == keys.p then printDocument()
    elseif k == keys.f then chooseColor()
    elseif k == keys.q then quit()
    elseif k == keys.a then
        anchor = { 1, 1 }
        cp = #doc.paras
        ci = #doc.paras[cp].t + 1
    elseif k == keys.left then
        local p, i = wordLeft()
        moveTo(p, i, shift)
    elseif k == keys.right then
        local p, i = wordRight()
        moveTo(p, i, shift)
    elseif k == keys.home then
        moveTo(1, 1, shift)
    elseif k == keys["end"] then
        moveTo(#doc.paras, #doc.paras[#doc.paras].t + 1, shift)
    else
        return false
    end
    return true
end

local function onKey(k)
    local L, col = lineOf(cp, ci)
    local keepGoal = false
    if k == keys.left then
        if not shift and anchor and selRange() then
            local p1, i1 = selRange()
            moveTo(p1, i1, false)
        elseif ci > 1 then
            moveTo(cp, ci - 1, shift)
        elseif cp > 1 then
            moveTo(cp - 1, #doc.paras[cp - 1].t + 1, shift)
        end
    elseif k == keys.right then
        if not shift and anchor and selRange() then
            local _, _, p2, i2 = selRange()
            moveTo(p2, i2, false)
        elseif ci <= #doc.paras[cp].t then
            moveTo(cp, ci + 1, shift)
        elseif cp < #doc.paras then
            moveTo(cp + 1, 1, shift)
        end
    elseif k == keys.up or k == keys.down or k == keys.pageUp or k == keys.pageDown then
        goalCol = goalCol or col
        local step = (k == keys.up and -1) or (k == keys.down and 1)
            or (k == keys.pageUp and -viewH) or viewH
        local target = math.max(1, math.min(#layout(), L + step))
        if target ~= L then
            local p, i = posAt(target, goalCol)
            moveTo(p, i, shift)
        elseif step < 0 then
            local p, i = posAt(1, 1)
            moveTo(p, i, shift)
        else
            local ls = layout()
            local p, i = posAt(#ls, PAGE_W + 2)
            moveTo(p, i, shift)
        end
        keepGoal = true
    elseif k == keys.home then
        local ln = layout()[L]
        moveTo(ln.p, ln.s, shift)
    elseif k == keys["end"] then
        local ln = layout()[L]
        -- in einer umbrochenen Zeile vor das letzte Zeichen (das Leerzeichen am Umbruch)
        moveTo(ln.p, ln.last and ln.e + 1 or ln.e, shift)
    elseif k == keys.backspace then
        backspace()
    elseif k == keys.delete then
        deleteForward()
    elseif k == keys.enter or k == keys.numPadEnter then
        insertText("\n")
    elseif k == keys.tab then
        insertText("    ")
    elseif k == keys.f1 then
        showHelp()
        resetMods()
    else
        return
    end
    if not keepGoal then goalCol = nil end
    ensureVisible()
end

local function editor()
    ensureVisible()
    redraw()
    local msgTimer
    while running do
        local ev = { os.pullEventRaw() }
        local e = ev[1]
        local draw = true
        if e == "terminate" then
            quit()
        elseif e == "char" then
            insertText(ev[2])
            goalCol = nil
            ensureVisible()
        elseif e == "paste" then
            insertText(ev[2])
            goalCol = nil
            ensureVisible()
        elseif e == "key" then
            local k = ev[2]
            if k == keys.leftCtrl or k == keys.rightCtrl then
                ctrl, ctrlUsed = true, false
                draw = false
            elseif k == keys.leftShift or k == keys.rightShift then
                shift = true
                draw = false
            elseif k == keys.leftAlt or k == keys.rightAlt then
                alt = true
                if ctrl then ctrlUsed = true end
                draw = false
            elseif ctrl and not alt then
                ctrlUsed = true
                local wasShift = shift
                if shortcut(k) then ensureVisible() end
                if k ~= keys.left and k ~= keys.right and k ~= keys.home and k ~= keys["end"]
                    and k ~= keys.a then
                    resetMods()
                else
                    shift = wasShift
                end
            else
                onKey(k)
            end
        elseif e == "key_up" then
            local k = ev[2]
            if k == keys.leftCtrl or k == keys.rightCtrl then
                local tapped = ctrl and not ctrlUsed and not alt
                ctrl = false
                if tapped then
                    menuMode(1, false)
                    resetMods()
                end
            elseif k == keys.leftShift or k == keys.rightShift then
                shift = false
            elseif k == keys.leftAlt or k == keys.rightAlt then
                alt = false
            end
            draw = true
        elseif e == "mouse_click" or e == "monitor_touch" then
            local button, mx, my = ev[2], ev[3], ev[4]
            if e == "monitor_touch" then button = 1 end
            if my == 1 then
                for j, span in ipairs(menuSpan) do
                    if mx >= span[1] and mx <= span[2] then
                        menuMode(j, true)
                        resetMods()
                        break
                    end
                end
            elseif my >= viewTop and my <= viewBottom and button == 1 then
                local p, i = screenPos(mx, my)
                if shift then
                    moveTo(p, i, true)
                else
                    anchor = { p, i }
                    cp, ci = p, i
                end
                dragging = true
                goalCol = nil
            elseif my == sh - 1 then
                os.queueEvent("word_refresh")
            end
        elseif e == "mouse_drag" then
            local mx, my = ev[3], ev[4]
            if dragging then
                if my < viewTop then
                    scroll = math.max(0, scroll - 1)
                    my = viewTop
                elseif my > viewBottom then
                    scroll = scroll + 1
                    clampScroll()
                    my = viewBottom
                end
                local p, i = screenPos(mx, my)
                cp, ci = p, i
                if not anchor then anchor = { p, i } end
            end
        elseif e == "mouse_up" then
            dragging = false
        elseif e == "mouse_scroll" then
            scroll = scroll + ev[2] * 3
            clampScroll()
        elseif e == "term_resize" then
            geometry()
            ensureVisible()
        elseif e == "word_supplies" then
            draw = not menuActive
        elseif e == "timer" and ev[2] == msgTimer then
            msgTimer = nil
        else
            draw = false
        end
        if draw and running then
            redraw()
            if message and not msgTimer then msgTimer = os.startTimer(4.2) end
        end
    end
end

local function supplier()
    while running do
        if not printing then
            pcall(refreshSupplies)
            os.queueEvent("word_supplies")
        end
        local t = os.startTimer(8)
        while true do
            local e, id = os.pullEventRaw()
            if (e == "timer" and id == t) or e == "word_refresh" or e == "peripheral"
                or e == "peripheral_detach" then
                break
            end
        end
    end
end

-- ----------------------------------------------------------------------
-- Start
-- ----------------------------------------------------------------------

if sw < PAGE_W or sh < 8 then
    printError("word braucht einen Bildschirm mit mindestens " .. PAGE_W .. " x 8 Zeichen.")
    return
end

if tArgs[1] then
    loadPath(resolve(tArgs[1]))
end

local ok, err = pcall(parallel.waitForAny, editor, supplier)

term.setCursorBlink(false)
term.setBackgroundColor(colors.black)
term.setTextColor(colors.white)
term.clear()
term.setCursorPos(1, 1)
if not ok and err and not tostring(err):find("Terminated") then
    printError(err)
end
