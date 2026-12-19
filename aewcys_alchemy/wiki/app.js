(() => {
  "use strict";

  const DATA = window.ALCHEMY_WIKI_DATA;
  if (!DATA) {
    document.body.innerHTML = "<div style='padding:40px;font-size:16px;'>未加载到 data.js，请先运行 <code>python tools/build_wiki_data.py</code></div>";
    return;
  }

  // ==================== LOOKUP MAPS ====================
  const HERB_MAP = new Map(DATA.herbs.map(h => [h.id, h]));
  const RECIPE_MAP = new Map(DATA.recipes.map(r => [r.pillId, r]));
  const TRAIT_MAP = new Map(DATA.traits.map(t => [t.id, t]));
  const ELEM_MAP = new Map((DATA.elements || []).map(e => [e.id, e]));
  const CONCRETE_ELEMS = ["metal", "wood", "water", "fire", "earth"];
  const THERMAL_MAP = new Map(DATA.thermalBands.map(b => [b.id, b]));
  const TIER_MAP = new Map(DATA.tiers.map(t => [t.level, t]));
  const CAULDRON_MAP = new Map(DATA.cauldrons.map(c => [c.id, c]));

  const FLAME_META = {
    any: { name: "凡火或魂火", short: "任意火", icon: "🔥" },
    ordinary: { name: "凡火", short: "凡火", icon: "🔥" },
    soul: { name: "魂火", short: "魂火", icon: "💠" },
    dual: { name: "红蓝双火", short: "双火", icon: "☯" },
  };

  const MATURITY_CYCLE = [
    { id: "mature", label: "成熟 1.0×", mult: 1.0, cls: "" },
    { id: "century", label: "百年 1.5×", mult: 1.5, cls: "century" },
    { id: "damaged", label: "残株 0.6×", mult: 0.6, cls: "damaged" },
  ];

  // Reverse index: herbId -> { exactRecipes[], traitRecipes[] }
  const HERB_USAGE = new Map();
  for (const h of DATA.herbs) {
    const exactRecipes = [];
    const traitRecipes = [];
    for (const r of DATA.recipes) {
      if (r.ingredients.includes(h.id) || r.mutationCatalyst === h.id) {
        exactRecipes.push(r);
      }
      if (!h.toxic && !r.isMutation && r.traitRequirements && r.traitRequirements.length) {
        const matched = [];
        for (const req of r.traitRequirements) {
          let mult = 0;
          let role = "";
          if (h.primaryTrait === req.trait) { mult = 1.0; role = "主性"; }
          else if (h.secondaryTrait === req.trait) { mult = 0.5; role = "辅性"; }
          if (mult > 0) {
            const matureVal = h.potency * mult;
            const centuryVal = h.potency * 1.5 * mult;
            matched.push({
              trait: req.trait,
              role,
              reqPotency: req.minPotency,
              maturePct: Math.min(999, Math.round((matureVal / req.minPotency) * 100)),
              centuryPct: Math.min(999, Math.round((centuryVal / req.minPotency) * 100)),
            });
          }
        }
        if (matched.length > 0) {
          const bestPct = Math.max(...matched.map(x => x.maturePct));
          traitRecipes.push({ recipe: r, matched, bestPct });
        }
      }
    }
    traitRecipes.sort((a, b) => b.bestPct - a.bestPct || a.recipe.tier - b.recipe.tier);
    HERB_USAGE.set(h.id, { exactRecipes, traitRecipes });
  }

  // ==================== HELPERS ====================
  function esc(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function cleanPillName(name) {
    return String(name || "").replace(/（[凡黄玄极灵天仙]品）$/, "");
  }

  function formatThermal(val) {
    return val > 0 ? `+${val}` : `${val}`;
  }

  function roman(level1Based) {
    const map = ["I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"];
    return map[Math.max(0, Math.min(map.length - 1, level1Based - 1))] || String(level1Based);
  }

  function renderIcon(item, size = 28) {
    if (!item) return `<span class="emoji-icon" style="width:${size}px;height:${size}px;font-size:${Math.round(size * 0.72)}px">🧪</span>`;
    if (item.icon) {
      return `<img class="pixel-icon" src="${item.icon}" alt="${esc(item.name)}" width="${size}" height="${size}" />`;
    }
    const emo = item.emoji || "🧪";
    return `<span class="emoji-icon" style="width:${size}px;height:${size}px;font-size:${Math.round(size * 0.75)}px">${emo}</span>`;
  }

  function renderTierBadge(level) {
    const t = TIER_MAP.get(level) || TIER_MAP.get(1);
    return `<span class="tier-badge" style="background:${t.color}">${level}阶·${t.name}</span>`;
  }

  function renderThermalBadge(bandId, extraText = "") {
    const b = THERMAL_MAP.get(bandId) || THERMAL_MAP.get("balanced");
    return `<span class="thermal-pill" style="color:${b.color};background:${b.bg};border-color:${b.color}44">${b.name}${extraText ? " " + esc(extraText) : ""}</span>`;
  }

  function renderTraitTag(traitId, extra = "") {
    const t = TRAIT_MAP.get(traitId);
    if (!t) return "";
    return `<span class="trait-tag"><span class="dot" style="background:${t.color}"></span>${t.name}${extra ? " " + esc(extra) : ""}</span>`;
  }

  function renderElementBadge(elemId, extra = "") {
    if (!elemId || elemId === "none") return "";
    const e = ELEM_MAP.get(elemId);
    if (!e) return "";
    return `<span class="elem-badge" style="color:${e.color};background:${e.bg};border-color:${e.color}44" title="${esc(e.desc)}">${e.icon}${e.name}${extra ? " " + esc(extra) : ""}</span>`;
  }

  function elemGenerates(src, dst) {
    if (!src || !dst || src === "none" || dst === "none") return false;
    if (src === "primordial") return true;
    const cycle = { wood: "fire", fire: "earth", earth: "metal", metal: "water", water: "wood" };
    return cycle[src] === dst;
  }

  function elemResonates(src, dst) {
    if (!src || !dst || src === "none" || dst === "none") return false;
    if (src === "primordial" || dst === "primordial") return true;
    return src === dst || elemGenerates(src, dst);
  }

  function hasFiveElementResonance(recipe, allSlots) {
    const target = recipe?.element;
    if (!target || target === "none" || !allSlots || allSlots.length === 0) return false;
    const weights = {};
    for (const s of allSlots) {
      if (!s.herb || s.herb.toxic) continue;
      const el = s.herb.element || "none";
      if (el === "primordial") return true;
      if (CONCRETE_ELEMS.includes(el)) {
        const eff = Math.max(1, s.herb.potency * (s.herb.isSpiritHerb ? s.mat.mult : 1.0));
        weights[el] = (weights[el] || 0) + eff;
      }
    }
    const vals = Object.values(weights);
    if (!vals.length) return false;
    const maxW = Math.max(...vals);
    for (const [k, w] of Object.entries(weights)) {
      if (w + 0.01 >= maxW && elemResonates(k, target)) return true;
    }
    return false;
  }

  function applySpiritRootBoost1000(current5, targetIdx, delta) {
    const clean = current5.map(v => Math.max(0, Number(v) || 0));
    let total = clean.reduce((a, b) => a + b, 0);
    if (total <= 0) {
      for (let i = 0; i < 5; i++) clean[i] = 200;
      total = 1000;
    }
    const added = Math.max(0, Math.round(delta));
    const denom = total + added;
    const out = clean.map((v, i) => Math.round(((v + (i === targetIdx ? added : 0)) * 1000) / denom));
    const sum = out.reduce((a, b) => a + b, 0);
    if (targetIdx >= 0 && targetIdx < 5) out[targetIdx] = Math.max(0, out[targetIdx] + (1000 - sum));
    return out;
  }

  function classifySpiritRoot1000(weights5) {
    const allBalanced = weights5.every(w => w >= 180 && w <= 220);
    if (allBalanced) {
      return { name: "✨ 五行混元道根（隐藏平衡）", color: "#8740c2", activeCount: 5 };
    }
    const active = [];
    for (let i = 0; i < 5; i++) {
      if (weights5[i] >= 100) active.push(ELEM_MAP.get(CONCRETE_ELEMS[i])?.name || "");
    }
    const n = active.length;
    if (n <= 1) return { name: `🌟 ${active[0] || "极纯"}天灵根（单灵根）`, color: "#c97a00", activeCount: 1 };
    if (n === 2) return { name: `💎 ${active.join("")}双灵根（真灵根）`, color: "#1a78b8", activeCount: 2 };
    if (n === 3) return { name: `🌿 ${active.join("")}三灵根`, color: "#1f8f5a", activeCount: 3 };
    if (n === 4) return { name: `🪨 ${active.join("")}四灵根`, color: "#6b7280", activeCount: 4 };
    return { name: "五行杂灵根", color: "#8a5a3c", activeCount: 5 };
  }

  function thermalBandOf(net) {
    if (net <= -16) return "overcooled";
    if (net <= -6) return "cool";
    if (net <= 5) return "balanced";
    if (net <= 15) return "warm";
    return "overheated";
  }

  function thermalBandOrdinal(bandId) {
    return DATA.thermalBands.findIndex(b => b.id === bandId);
  }

  function danduMultiplierFor(quality) {
    if (!quality) return 1.0;
    const map = {
      FLAWED: 1.8,
      COARSE: 1.4,
      STANDARD: 1.0,
      FINE: 0.75,
      REFINED: 0.50,
      TRIB_ONE: 0.25,
      TRIB_TWO: 0.10,
      DAO_INITIAL: 0.0,
      DAO_FULL: 0.0,
      DAO_APEX: 0.0,
    };
    return map[quality.id] ?? 1.0;
  }

  function formatXianxiaStatText(s, scale) {
    if (!s.scales || !s.base) return s.label;
    const raw = s.base * scale;
    const val = raw >= 100 ? Math.round(raw) : Number(raw.toFixed(1).replace(/\.0$/, ""));
    const prefix = s.label.includes("消解") || s.label.includes("清") ? "-" : "+";
    return `${s.label} ${prefix}${val}${s.unit || ""}`;
  }

  function summarizeXianxiaPlain(xx, quality = DATA.qualityTiers[2]) {
    if (!xx) return "—";
    const scale = quality.mult;
    const parts = (xx.stats || []).map(s => formatXianxiaStatText(s, scale));
    const dd = Math.round((xx.danduBase || 0) * danduMultiplierFor(quality));
    parts.push(dd > 0 ? `丹毒 +${dd}` : "无丹毒");
    return `${xx.role || ""} ${parts.join(" · ")}`.trim();
  }

  function renderXianxiaSummaryHtml(xx, quality = DATA.qualityTiers[2]) {
    if (!xx) return `<div class="effect-summary">—</div>`;
    const scale = quality.mult;
    const dd = Math.round((xx.danduBase || 0) * danduMultiplierFor(quality));
    const lines = (xx.stats || []).map(s => formatXianxiaStatText(s, scale));
    return `
      <div class="xx-summary">
        <div class="xx-role-row">
          <span class="xx-role-badge">${esc(xx.role)}</span>
          <span class="xx-dandu-badge ${dd === 0 ? "zero" : ""}">${dd === 0 ? "零丹毒" : `丹毒 +${dd}`}</span>
        </div>
        <div class="xx-stat-line">${esc(lines.join(" · "))}</div>
      </div>
    `;
  }

  function clampVanillaEffect(e, rawTicks, rawAmp) {
    let ticks = rawTicks;
    let amp = rawAmp;
    let extraHeal = 0;
    if (e.key === "DAMAGE_RESISTANCE" && amp > 3) {
      const excess = amp - 3;
      amp = 3;
      ticks = Math.round(ticks * (1.0 + 0.35 * excess));
    } else if ((e.key === "HEALTH_BOOST" || e.key === "ABSORPTION") && amp > 4) {
      const excess = amp - 4;
      amp = 4;
      ticks = Math.round(ticks * (1.0 + 0.25 * excess));
      if (e.key === "HEALTH_BOOST") extraHeal = excess * 4.0;
    }
    return { durSec: Math.round(ticks / 20), amp, extraHeal };
  }

  function renderDoseBadge(maxDoses) {
    if (maxDoses > 0) {
      return `<span class="flame-tag" style="color:#9a5b13;border-color:#d9770644;background:#fef3c755" title="限服 ${maxDoses} 颗；服满后可用高成色补差">💊 限服${maxDoses}颗</span>`;
    }
    return `<span class="flame-tag" title="无限服用">♾ 无限服</span>`;
  }

  function summarizeEffects(effObj, quality = DATA.qualityTiers[2]) {
    if (!effObj) return "—";
    const vanillaOn = DATA.meta?.vanillaEffectsEnabled !== false;
    const parts = [];
    const scale = quality.mult;
    const ampBoost = quality.amp;
    let bonusHeal = 0;
    const effParts = [];
    if (vanillaOn) {
      for (const e of effObj.effects || []) {
        const rawTicks = e.scalesDuration ? Math.round(e.baseTicks * scale) : e.baseTicks;
        let rawAmp = e.baseAmp + (e.scalesAmp ? ampBoost : 0);
        if (e.note && e.note.includes("精成及以上等级+1") && quality.canonical >= 83) rawAmp += 1;
        if (e.note && e.note.includes("仅精成及以上") && quality.canonical < 83) continue;
        const cl = clampVanillaEffect(e, rawTicks, rawAmp);
        bonusHeal += cl.extraHeal;
        effParts.push(`${e.name} ${roman(cl.amp + 1)} (${cl.durSec}s)`);
      }
    }
    if (effObj.clearHarmful) parts.push("清除负面效果");
    if (effObj.healBase > 0 || bonusHeal > 0) {
      const hp = (effObj.healBase * scale + bonusHeal).toFixed(1).replace(/\.0$/, "");
      parts.push(`瞬回 ${hp} 生命`);
    }
    if (effObj.permArmorBase > 0) {
      const arm = (effObj.permArmorBase * scale).toFixed(1).replace(/\.0$/, "");
      parts.push(`永久防御 +${arm}`);
    }
    if (effObj.combatSec > 0 && effObj.combatAtkBase > 0) {
      const atk = (effObj.combatAtkBase * scale).toFixed(1).replace(/\.0$/, "");
      const spellPct = Math.round((effObj.combatSpellBase || 0) * scale * 100);
      parts.push(spellPct > 0
        ? `限时 攻击 +${atk} · 法攻 +${spellPct}% (${effObj.combatSec}s)`
        : `限时 攻击 +${atk} (${effObj.combatSec}s)`);
    }
    if (effObj.speedSec > 0 && effObj.speedBase > 0) {
      const spd = Math.min(0.35, effObj.speedBase * scale).toFixed(3).replace(/\.?0+$/, "");
      parts.push(`限时 移速 +${spd} (${effObj.speedSec}s)`);
    }
    parts.push(...effParts);
    if (!parts.length && !vanillaOn) return "仅修仙联动生效";
    return parts.join(" · ") || "—";
  }

  function computeThermalGuide(recipe) {
    let mainSum = 0;
    for (const id of recipe.ingredients) {
      const h = HERB_MAP.get(id);
      if (h) mainSum += h.thermal;
    }
    const pref = THERMAL_MAP.get(recipe.preferredThermal) || THERMAL_MAP.get("balanced");
    const allowedFlames = recipe.flame === "ordinary" ? ["ordinary"]
      : recipe.flame === "soul" ? ["soul"]
      : recipe.flame === "dual" ? ["dual"]
      : ["ordinary", "soul", "dual"];
    const flameOffsets = { ordinary: 6, soul: -6, dual: 0 };

    // Find best allowed flame closest to preferred band midpoint
    const mid = (pref.min + pref.max) / 2;
    let bestFlame = allowedFlames[0];
    let bestNet = mainSum + flameOffsets[bestFlame];
    let bestDist = Math.abs(bestNet - mid);

    for (const fl of allowedFlames) {
      const net = Math.max(-25, Math.min(25, mainSum + flameOffsets[fl]));
      const d = Math.abs(net - mid);
      const inBand = thermalBandOf(net) === pref.id;
      const bestInBand = thermalBandOf(bestNet) === pref.id;
      if ((inBand && !bestInBand) || (inBand === bestInBand && d < bestDist)) {
        bestFlame = fl;
        bestNet = net;
        bestDist = d;
      }
    }

    const hitDirect = thermalBandOf(bestNet) === pref.id;
    const allAuxPool = DATA.herbs.filter(h => h.canBeAux && !h.toxic);
    const neutralAux = allAuxPool
      .map(h => {
        const after = Math.max(-25, Math.min(25, bestNet + h.thermal));
        return { herb: h, after, hit: thermalBandOf(after) === pref.id, dist: Math.abs(after - mid) };
      })
      .filter(x => x.hit)
      .sort((a, b) => a.herb.tier - b.herb.tier || Math.abs(a.herb.thermal) - Math.abs(b.herb.thermal) || a.dist - b.dist);

    let suggestedAux = [];
    if (!hitDirect) {
      suggestedAux = allAuxPool
        .filter(h => h.tier <= Math.max(3, recipe.tier + 1))
        .map(h => {
          const after = Math.max(-25, Math.min(25, bestNet + h.thermal));
          return { herb: h, after, hit: thermalBandOf(after) === pref.id, dist: Math.abs(after - mid) };
        })
        .filter(x => x.hit)
        .sort((a, b) => a.herb.tier - b.herb.tier || a.dist - b.dist)
        .slice(0, 4);
    }

    return { mainSum, pref, bestFlame, bestNet, hitDirect, suggestedAux, neutralAux };
  }

  // ==================== APP STATE ====================
  const state = {
    activeTab: "recipes",
    theme: localStorage.getItem("alchemy_wiki_theme") || "light",

    // Recipes filter
    rSearch: "",
    rCategory: "all",
    rTier: 0,
    rElement: "all",
    rRootFilter: "all",
    rThermal: "all",
    rFlame: "all",
    rTrait: "all",
    rSort: "category-asc",
    rView: "table",
    effectMode: localStorage.getItem("alchemy_wiki_effmode_v2") || (DATA.meta?.vanillaEffectsEnabled === false ? "xianxia" : "vanilla"), // 'vanilla' (direct/instant when disabled) | 'xianxia'

    // Herbs filter
    hSearch: "",
    hCat: "all",
    hTier: 0,
    hElement: "all",
    hThermal: "all",
    hEco: "all",
    hTrait: "all",
    hSort: "default",

    // Simulator state
    sim: {
      cauldron: "BAGUA",
      flame: "ordinary",
      plaqueTier: 7,
      spires: 4,
      coldTier: 2,
      mains: [null, null, null, null, null], // { id, maturityIdx }
      aux: [null, null],
      pickerTarget: "main", // 'main' | 'aux'
      pickerSearch: "",
      pickerTier: 0,
    },
  };

  // ==================== THEME & NAVIGATION ====================
  function applyTheme(t) {
    state.theme = t;
    document.documentElement.setAttribute("data-theme", t);
    localStorage.setItem("alchemy_wiki_theme", t);
    const btn = document.getElementById("btn-theme");
    btn.textContent = t === "dark" ? "☀️ 宣纸" : "🌙 玄墨";
  }

  function setEffectMode(mode) {
    state.effectMode = mode === "xianxia" ? "xianxia" : "vanilla";
    localStorage.setItem("alchemy_wiki_effmode_v2", state.effectMode);
    document.getElementById("eff-vanilla-btn")?.classList.toggle("active", state.effectMode === "vanilla");
    document.getElementById("eff-xianxia-btn")?.classList.toggle("active", state.effectMode === "xianxia");
    renderRecipes();
    if (state.activeTab === "simulator") renderSimulatorOutput();
  }

  function switchTab(tabId) {
    state.activeTab = tabId;
    document.querySelectorAll(".nav-tab").forEach(btn => {
      const on = btn.dataset.tab === tabId;
      btn.classList.toggle("active", on);
      btn.setAttribute("aria-selected", on ? "true" : "false");
    });
    document.querySelectorAll(".tab-panel").forEach(p => {
      p.classList.toggle("active", p.id === `tab-${tabId}`);
    });
    if (tabId === "simulator") renderSimulator();
  }

  // ==================== FILTER CHIPS BUILDERS ====================
  function buildFilterChips() {
    // Recipe categories
    const rCatEl = document.getElementById("filter-recipe-category");
    if (rCatEl) {
      const catCounts = new Map();
      for (const r of DATA.recipes) {
        catCounts.set(r.category, (catCounts.get(r.category) || 0) + 1);
      }
      rCatEl.innerHTML = [
        `<button class="chip ${state.rCategory === "all" ? "active" : ""}" data-val="all">全部 (${DATA.recipes.length})</button>`,
        ...(DATA.categories || []).map(c =>
          `<button class="chip ${state.rCategory === c.id ? "active" : ""}" data-val="${esc(c.id)}">${esc(c.name)} (${catCounts.get(c.id) || 0})</button>`
        ),
      ].join("");
      rCatEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
        state.rCategory = btn.dataset.val;
        buildFilterChips();
        renderRecipes();
      });
    }

    // Recipe tiers
    const rTierEl = document.getElementById("filter-recipe-tier");
    const tierCounts = new Map();
    let tierTotal = 0;
    for (const r of DATA.recipes) {
      if (state.rRootFilter === "exclude" && r.rootWeightBonus > 0) continue;
      if (state.rRootFilter === "only" && !(r.rootWeightBonus > 0)) continue;
      tierCounts.set(r.tier, (tierCounts.get(r.tier) || 0) + 1);
      tierTotal++;
    }
    rTierEl.innerHTML = [
      `<button class="chip ${state.rTier === 0 ? "active" : ""}" data-val="0">全部 (${tierTotal})</button>`,
      ...DATA.tiers.map(t =>
        `<button class="chip ${state.rTier === t.level ? "active" : ""}" data-val="${t.level}">
          <span class="dot" style="background:${t.color}"></span>${t.level}阶${t.name} (${tierCounts.get(t.level) || 0})
        </button>`
      ),
    ].join("");
    rTierEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
      state.rTier = Number(btn.dataset.val);
      buildFilterChips();
      renderRecipes();
    });

    // Recipe Five Elements + Spirit Root filter
    const rElemEl = document.getElementById("filter-recipe-element");
    if (rElemEl) {
      rElemEl.innerHTML = [
        `<button class="chip ${state.rElement === "all" ? "active" : ""}" data-val="all">全部五行</button>`,
        ...(DATA.elements || []).map(e =>
          `<button class="chip ${state.rElement === e.id ? "active" : ""}" data-val="${e.id}" title="${esc(e.desc)}">
            <span class="dot" style="background:${e.color}"></span>${e.icon} ${e.name}
          </button>`
        ),
      ].join("");
      rElemEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
        state.rElement = btn.dataset.val;
        buildFilterChips();
        renderRecipes();
      });
    }

    const rRootEl = document.getElementById("filter-recipe-root");
    if (rRootEl) {
      const rootCount = DATA.recipes.filter(r => r.rootWeightBonus > 0).length;
      const nonRootCount = DATA.recipes.length - rootCount;
      rRootEl.innerHTML = [
        `<button class="chip ${state.rRootFilter === "all" ? "active" : ""}" data-val="all">全部 (${DATA.recipes.length})</button>`,
        `<button class="chip ${state.rRootFilter === "exclude" ? "active" : ""}" data-val="exclude" title="隐藏 25 味灵根权重丹">🚫 排除灵根权重 (${nonRootCount})</button>`,
        `<button class="chip ${state.rRootFilter === "only" ? "active" : ""}" data-val="only" title="仅看 25 味灵根权重丹">🌟 仅灵根权重 (${rootCount})</button>`,
      ].join("");
      rRootEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
        state.rRootFilter = btn.dataset.val;
        buildFilterChips();
        renderRecipes();
      });
    }

    // Recipe thermal
    const rThermEl = document.getElementById("filter-recipe-thermal");
    rThermEl.innerHTML = [
      `<button class="chip ${state.rThermal === "all" ? "active" : ""}" data-val="all">全部</button>`,
      ...DATA.thermalBands.map(b =>
        `<button class="chip ${state.rThermal === b.id ? "active" : ""}" data-val="${b.id}">
          <span class="dot" style="background:${b.color}"></span>${b.name}
        </button>`
      ),
    ].join("");
    rThermEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
      state.rThermal = btn.dataset.val;
      buildFilterChips();
      renderRecipes();
    });

    // Recipe flame
    const rFlameEl = document.getElementById("filter-recipe-flame");
    rFlameEl.innerHTML = [
      { id: "all", name: "全部" },
      { id: "any", name: "任意火" },
      { id: "ordinary", name: "凡火" },
      { id: "soul", name: "魂火" },
      { id: "dual", name: "双火" },
    ].map(f => `<button class="chip ${state.rFlame === f.id ? "active" : ""}" data-val="${f.id}">${f.name}</button>`).join("");
    rFlameEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
      state.rFlame = btn.dataset.val;
      buildFilterChips();
      renderRecipes();
    });

    // Recipe traits
    const rTraitEl = document.getElementById("filter-recipe-trait");
    rTraitEl.innerHTML = [
      `<button class="chip ${state.rTrait === "all" ? "active" : ""}" data-val="all">全部药性</button>`,
      ...DATA.traits.map(t =>
        `<button class="chip ${state.rTrait === t.id ? "active" : ""}" data-val="${t.id}" title="${esc(t.desc)}">
          <span class="dot" style="background:${t.color}"></span>${t.name}
        </button>`
      ),
    ].join("");
    rTraitEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
      state.rTrait = btn.dataset.val;
      buildFilterChips();
      renderRecipes();
    });

    // Herb category / Aux role filter (100% pure mod spirit-herb catalog)
    const hCatEl = document.getElementById("filter-herb-cat");
    const neutralCount = DATA.herbs.filter(h => Math.abs(h.thermal) <= 2).length;
    const guardCount = DATA.herbs.filter(h => h.tribulationGuard >= 0.14).length;
    const yieldCount = DATA.herbs.filter(h => h.bonusYield > 0).length;
    hCatEl.innerHTML = [
      { id: "all", name: `全部 (${DATA.herbs.length})` },
      { id: "neutral", name: `☯ 温和药引 (${neutralCount})` },
      { id: "guard", name: `🛡 强效护劫 (${guardCount})` },
      { id: "yield", name: `🎁 增产佐药 (${yieldCount})` },
    ].map(c => `<button class="chip ${state.hCat === c.id ? "active" : ""}" data-val="${c.id}">${c.name}</button>`).join("");
    hCatEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
      state.hCat = btn.dataset.val;
      buildFilterChips();
      renderHerbs();
    });

    // Herb tier
    const hTierEl = document.getElementById("filter-herb-tier");
    hTierEl.innerHTML = [
      `<button class="chip ${state.hTier === 0 ? "active" : ""}" data-val="0">全阶</button>`,
      ...DATA.tiers.map(t =>
        `<button class="chip ${state.hTier === t.level ? "active" : ""}" data-val="${t.level}">
          <span class="dot" style="background:${t.color}"></span>${t.level}阶
        </button>`
      ),
    ].join("");
    hTierEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
      state.hTier = Number(btn.dataset.val);
      buildFilterChips();
      renderHerbs();
    });

    // Herb thermal
    const hThermEl = document.getElementById("filter-herb-thermal");
    hThermEl.innerHTML = [
      `<button class="chip ${state.hThermal === "all" ? "active" : ""}" data-val="all">全部</button>`,
      ...DATA.thermalBands.map(b =>
        `<button class="chip ${state.hThermal === b.id ? "active" : ""}" data-val="${b.id}">
          <span class="dot" style="background:${b.color}"></span>${b.name}
        </button>`
      ),
    ].join("");
    hThermEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
      state.hThermal = btn.dataset.val;
      buildFilterChips();
      renderHerbs();
    });

    // Herb eco
    const hEcoEl = document.getElementById("filter-herb-eco");
    hEcoEl.innerHTML = [
      { id: "all", name: "全部" },
      { id: "aquatic", name: "🌊 水生浮莲" },
      { id: "soul", name: "🪦 灵魂土可种" },
      { id: "night", name: "🌙 夜间绽放" },
    ].map(e => `<button class="chip ${state.hEco === e.id ? "active" : ""}" data-val="${e.id}">${e.name}</button>`).join("");
    hEcoEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
      state.hEco = btn.dataset.val;
      buildFilterChips();
      renderHerbs();
    });

    // Herb Five Elements
    const hElemEl = document.getElementById("filter-herb-element");
    if (hElemEl) {
      hElemEl.innerHTML = [
        `<button class="chip ${state.hElement === "all" ? "active" : ""}" data-val="all">全部五行</button>`,
        ...(DATA.elements || []).map(e =>
          `<button class="chip ${state.hElement === e.id ? "active" : ""}" data-val="${e.id}" title="${esc(e.desc)}">
            <span class="dot" style="background:${e.color}"></span>${e.icon} ${e.name}
          </button>`
        ),
      ].join("");
      hElemEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
        state.hElement = btn.dataset.val;
        buildFilterChips();
        renderHerbs();
      });
    }

    // Herb trait
    const hTraitEl = document.getElementById("filter-herb-trait");
    hTraitEl.innerHTML = [
      `<button class="chip ${state.hTrait === "all" ? "active" : ""}" data-val="all">全部药性</button>`,
      ...DATA.traits.map(t =>
        `<button class="chip ${state.hTrait === t.id ? "active" : ""}" data-val="${t.id}">
          <span class="dot" style="background:${t.color}"></span>${t.name}
        </button>`
      ),
    ].join("");
    hTraitEl.querySelectorAll(".chip").forEach(btn => btn.onclick = () => {
      state.hTrait = btn.dataset.val;
      buildFilterChips();
      renderHerbs();
    });
  }

  // ==================== TAB 1: RECIPES RENDERING ====================
  function getFilteredRecipes() {
    const q = state.rSearch.trim().toLowerCase();
    let list = DATA.recipes.filter(r => {
      if (state.rCategory !== "all" && r.category !== state.rCategory) return false;
      if (state.rTier && r.tier !== state.rTier) return false;
      if (state.rRootFilter === "exclude" && r.rootWeightBonus > 0) return false;
      if (state.rRootFilter === "only" && !(r.rootWeightBonus > 0)) return false;
      if (state.rElement !== "all" && r.element !== state.rElement) return false;
      if (state.rThermal !== "all" && r.preferredThermal !== state.rThermal) return false;
      if (state.rFlame !== "all" && r.flame !== state.rFlame) return false;
      if (state.rTrait !== "all" && !r.traitRequirements.some(tr => tr.trait === state.rTrait)) return false;
      if (q) {
        const hay = [
          r.name,
          cleanPillName(r.name),
          r.categoryName || "",
          ELEM_MAP.get(r.element)?.name || "",
          r.rootWeightBonus > 0 ? "灵根 权重 千分制" : "",
          ...r.ingredients.map(id => HERB_MAP.get(id)?.name || id),
          ...r.traitRequirements.map(tr => TRAIT_MAP.get(tr.trait)?.name || ""),
          summarizeEffects(r.effects),
          summarizeXianxiaPlain(r.xianxia),
          r.mutationCatalyst ? (HERB_MAP.get(r.mutationCatalyst)?.name || "") : "",
        ].join(" ").toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });

    list.sort((a, b) => {
      if (state.rSort === "category-asc") {
        const rootElemCmp = (a.category === "spirit_root" && b.category === "spirit_root")
          ? (a.elementOrder - b.elementOrder)
          : 0;
        return (a.categoryOrder - b.categoryOrder)
          || rootElemCmp
          || (a.tier - b.tier)
          || ((a.isMutation ? 1 : 0) - (b.isMutation ? 1 : 0))
          || a.name.localeCompare(b.name, "zh");
      }
      if (state.rSort === "tier-asc") return a.tier - b.tier || (a.isMutation ? 1 : 0) - (b.isMutation ? 1 : 0) || a.name.localeCompare(b.name, "zh");
      if (state.rSort === "tier-desc") return b.tier - a.tier || (a.isMutation ? 1 : 0) - (b.isMutation ? 1 : 0) || a.name.localeCompare(b.name, "zh");
      if (state.rSort === "thermal-asc") return thermalBandOrdinal(a.preferredThermal) - thermalBandOrdinal(b.preferredThermal) || a.tier - b.tier;
      if (state.rSort === "thermal-desc") return thermalBandOrdinal(b.preferredThermal) - thermalBandOrdinal(a.preferredThermal) || a.tier - b.tier;
      if (state.rSort === "brew-asc") return a.brewTicks - b.brewTicks || a.tier - b.tier;
      return 0;
    });
    return list;
  }

  function renderRecipes() {
    const list = getFilteredRecipes();
    document.getElementById("recipe-result-count").textContent = `共 ${list.length} / ${DATA.recipes.length} 味丹方`;
    const container = document.getElementById("recipe-list-container");

    if (list.length === 0) {
      container.innerHTML = `<div class="empty-state">无匹配丹方</div>`;
      return;
    }

    if (state.rView === "table") {
      const isXX = state.effectMode === "xianxia";
      container.innerHTML = `
        <div class="table-wrap">
          <table class="wiki-table">
            <thead>
              <tr>
                <th>品阶</th>
                <th>丹药名称</th>
                <th>古方主料</th>
                <th>药性需求</th>
                <th>火源 / 寒热</th>
                <th>
                  <span class="th-eff-wrap">
                    <span>${isXX ? "中成修仙加成" : (DATA.meta?.vanillaEffectsEnabled === false ? "即时直效" : "中成药效")}</span>
                    <button class="th-eff-toggle" id="th-eff-switch" title="切换显示模式">${isXX ? (DATA.meta?.vanillaEffectsEnabled === false ? "切至直效" : "切回原版") : "✨ 看修仙"}</button>
                  </span>
                </th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              ${list.map(r => renderRecipeRow(r)).join("")}
            </tbody>
          </table>
        </div>
      `;
      const thBtn = document.getElementById("th-eff-switch");
      if (thBtn) thBtn.onclick = () => setEffectMode(isXX ? "vanilla" : "xianxia");
    } else {
      container.innerHTML = `<div class="recipe-cards">${list.map(r => renderRecipeCard(r)).join("")}</div>`;
    }

    // Bind click handlers
    container.querySelectorAll("[data-open-recipe]").forEach(el => {
      el.addEventListener("click", () => openRecipeModal(el.dataset.openRecipe));
    });
    container.querySelectorAll("[data-open-herb]").forEach(el => {
      el.addEventListener("click", (ev) => {
        ev.stopPropagation();
        openHerbModal(el.dataset.openHerb);
      });
    });
    container.querySelectorAll("[data-load-sim]").forEach(el => {
      el.addEventListener("click", (ev) => {
        ev.stopPropagation();
        loadRecipeIntoSimulator(el.dataset.loadSim);
      });
    });
  }

  function renderIngredientChip(itemId, isCatalyst = false) {
    const h = HERB_MAP.get(itemId);
    if (!h) return `<span class="ing-chip">${esc(itemId)}</span>`;
    const tColor = h.thermal > 5 ? "#c94a14" : (h.thermal < -5 ? "#1b78b8" : "var(--text-soft)");
    return `
      <span class="ing-chip" data-open-herb="${esc(h.id)}" title="查 ${esc(h.name)} 图鉴">
        ${renderIcon(h, 18)}
        <span>${isCatalyst ? "辅:" : ""}${esc(h.name)}</span>
        <span class="ing-therm" style="color:${tColor}">${formatThermal(h.thermal)}</span>
      </span>
    `;
  }

  function renderRecipeRow(r) {
    const fl = FLAME_META[r.flame] || FLAME_META.any;
    const guide = computeThermalGuide(r);
    const sec = (r.brewTicks / 20).toFixed(0);
    return `
      <tr data-open-recipe="${esc(r.pillId)}">
        <td>${renderTierBadge(r.tier)}</td>
        <td>
          <div class="pill-cell">
            ${renderIcon(r, 32)}
            <div>
              <div class="pill-name">${esc(cleanPillName(r.name))}${renderElementBadge(r.element)}${r.rootWeightBonus > 0 ? `<span class="root-pill-tag">+${r.rootWeightBonus}根</span>` : ""}${r.isMutation ? `<span class="mutation-tag">异变</span>` : ""}${r.mutationResult ? `<span class="mutation-tag" style="background:#9b2c2c" title="可异变为${esc(r.mutationResultName)}">可异变</span>` : ""}</div>
              <div class="pill-sub">${esc(r.categoryName || "")} · ${sec}s · 主温 ${formatThermal(guide.mainSum)} · ${r.maxDoses > 0 ? `限${r.maxDoses}颗` : "无限"}</div>
            </div>
          </div>
        </td>
        <td>
          <div class="ing-list">
            ${r.ingredients.map(id => renderIngredientChip(id)).join("")}
            ${r.isMutation && r.mutationCatalyst ? renderIngredientChip(r.mutationCatalyst, true) : ""}
          </div>
        </td>
        <td>
          <div class="trait-req-list">
            ${r.traitRequirements.map(tr => renderTraitTag(tr.trait, `≥${Math.round(tr.minPotency)}`)).join("")}
          </div>
        </td>
        <td>
          <div style="display:flex;flex-direction:column;gap:4px;align-items:flex-start;">
            <span class="flame-tag">${fl.icon} ${fl.name}</span>
            ${renderThermalBadge(r.preferredThermal)}
          </div>
        </td>
        <td>${state.effectMode === "xianxia" ? renderXianxiaSummaryHtml(r.xianxia) : `<div class="effect-summary">${esc(summarizeEffects(r.effects))}</div>`}</td>
        <td>
          <div class="row-actions">
            <button class="mini-btn" data-open-recipe="${esc(r.pillId)}">详查</button>
            <button class="mini-btn accent" data-load-sim="${esc(r.pillId)}">进炉</button>
          </div>
        </td>
      </tr>
    `;
  }

  function renderRecipeCard(r) {
    const fl = FLAME_META[r.flame] || FLAME_META.any;
    return `
      <div class="recipe-card" data-open-recipe="${esc(r.pillId)}">
        <div class="card-top">
          <div class="pill-cell">
            ${renderIcon(r, 38)}
            <div>
              <div class="pill-name">${esc(cleanPillName(r.name))}${r.isMutation ? `<span class="mutation-tag">异变</span>` : ""}${r.rootWeightBonus > 0 ? `<span class="root-pill-tag">+${r.rootWeightBonus}根</span>` : ""}</div>
              <div style="display:flex;gap:5px;margin-top:3px;flex-wrap:wrap;">
                ${renderTierBadge(r.tier)}
                ${renderElementBadge(r.element)}
                <span class="flame-tag">${fl.icon} ${fl.short}</span>
                ${renderThermalBadge(r.preferredThermal)}
                ${renderDoseBadge(r.maxDoses)}
              </div>
            </div>
          </div>
          <button class="mini-btn accent" data-load-sim="${esc(r.pillId)}">进炉</button>
        </div>

        <div>
          <div class="card-section-lbl">古方主料</div>
          <div class="ing-list">
            ${r.ingredients.map(id => renderIngredientChip(id)).join("")}
            ${r.isMutation && r.mutationCatalyst ? renderIngredientChip(r.mutationCatalyst, true) : ""}
          </div>
        </div>

        <div>
          <div class="card-section-lbl">药性需求</div>
          <div class="trait-req-list">
            ${r.traitRequirements.map(tr => renderTraitTag(tr.trait, `≥${Math.round(tr.minPotency)}`)).join("")}
          </div>
        </div>

        <div style="border-top:1px dashed var(--border);padding-top:7px;">
          ${state.effectMode === "xianxia"
            ? renderXianxiaSummaryHtml(r.xianxia)
            : `<div class="effect-summary" style="max-width:none;">${esc(summarizeEffects(r.effects))}</div>`}
        </div>
      </div>
    `;
  }

  // ==================== TAB 2: HERBS RENDERING ====================
  function getFilteredHerbs() {
    const q = state.hSearch.trim().toLowerCase();
    let list = DATA.herbs.filter(h => {
      if (state.hCat === "neutral" && Math.abs(h.thermal) > 2) return false;
      if (state.hCat === "guard" && h.tribulationGuard < 0.14) return false;
      if (state.hCat === "yield" && !(h.bonusYield > 0)) return false;
      if (state.hCat !== "all" && !["neutral", "guard", "yield"].includes(state.hCat) && h.category !== state.hCat) return false;
      if (state.hTier && h.tier !== state.hTier) return false;
      if (state.hElement !== "all" && h.element !== state.hElement) return false;
      if (state.hThermal !== "all" && h.thermalBand !== state.hThermal) return false;
      if (state.hEco === "aquatic" && !h.aquatic) return false;
      if (state.hEco === "soul" && !h.allowSoulSoil) return false;
      if (state.hEco === "night" && !h.nightBloom) return false;
      if (state.hTrait !== "all" && h.primaryTrait !== state.hTrait && h.secondaryTrait !== state.hTrait) return false;
      if (q) {
        const hay = [
          h.name,
          ELEM_MAP.get(h.element)?.name || "",
          h.primaryTrait ? TRAIT_MAP.get(h.primaryTrait)?.name : "",
          h.secondaryTrait ? TRAIT_MAP.get(h.secondaryTrait)?.name : "",
          h.centuryCondition,
          h.distribution,
          h.plantStyle,
          h.lore,
          h.hint,
        ].join(" ").toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });

    list.sort((a, b) => {
      if (state.hSort === "tier-desc") return b.tier - a.tier || b.potency - a.potency;
      if (state.hSort === "thermal-asc") return a.thermal - b.thermal || a.tier - b.tier;
      if (state.hSort === "thermal-desc") return b.thermal - a.thermal || a.tier - b.tier;
      if (state.hSort === "potency-desc") return b.potency - a.potency || b.tier - a.tier;
      return (a.isSpiritHerb ? 0 : (a.toxic ? 2 : 1)) - (b.isSpiritHerb ? 0 : (b.toxic ? 2 : 1)) || a.tier - b.tier || b.potency - a.potency;
    });
    return list;
  }

  function renderHerbs() {
    const list = getFilteredHerbs();
    document.getElementById("herb-result-count").textContent = `共 ${list.length} / ${DATA.herbs.length} 株灵草`;
    const grid = document.getElementById("herb-grid");
    if (list.length === 0) {
      grid.innerHTML = `<div class="empty-state" style="grid-column:1/-1">无匹配灵草</div>`;
      return;
    }

    grid.innerHTML = list.map(h => {
      const usage = HERB_USAGE.get(h.id) || { exactRecipes: [], traitRecipes: [] };
      const ecoTags = [];
      if (h.aquatic) ecoTags.push("🌊水生");
      if (h.allowSoulSoil) ecoTags.push("🪦灵魂土");
      if (h.nightBloom) ecoTags.push("🌙夜绽");
      if (h.toxic) ecoTags.push("☠️毒物");
      else if (!h.isSpiritHerb) ecoTags.push("🧪辅料");

      return `
        <div class="herb-card" data-open-herb="${esc(h.id)}">
          <div class="herb-header">
            <div class="herb-icon-box">${renderIcon(h, 34)}</div>
            <div style="flex:1;min-width:0;">
              <div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap;">
                <span class="pill-name">${esc(h.name)}</span>
                ${renderTierBadge(h.tier)}
                ${renderElementBadge(h.element)}
              </div>
              <div class="pill-sub" style="margin-top:2px;">
                药力：<strong>${h.potency}</strong>${h.isSpiritHerb ? `（残 ${Math.round(h.potency * 0.6)} / 百 ${Math.round(h.potency * 1.5)}）` : ""}
              </div>
            </div>
          </div>

          <div class="herb-meta-row">
            ${renderThermalBadge(h.thermalBand, formatThermal(h.thermal))}
            ${h.primaryTrait ? renderTraitTag(h.primaryTrait, "主") : ""}
            ${h.secondaryTrait ? renderTraitTag(h.secondaryTrait, "辅") : ""}
            ${ecoTags.map(t => `<span class="flame-tag">${t}</span>`).join("")}
          </div>

          ${h.centuryCondition ? `<div class="herb-cond">🌱 <strong>百年伴生：</strong>${esc(h.centuryCondition)}</div>` : (h.hint ? `<div class="herb-cond">📖 ${esc(h.hint)}</div>` : "")}
          ${h.distribution ? `<div class="herb-cond" style="margin-top:4px;">🗺️ <strong>产地：</strong>${esc(h.distribution)}</div>` : ""}

          <div class="herb-footer">
            <span>古方 <strong>${usage.exactRecipes.length}</strong> · 推演 <strong>${usage.traitRecipes.length}</strong></span>
            <span>${h.plantStyle ? esc(h.plantStyle) : (h.canBeAux ? `辅料纯度 ${h.purityDelta >= 0 ? "+" : ""}${h.purityDelta}` : "不可作辅料")}</span>
          </div>
        </div>
      `;
    }).join("");

    grid.querySelectorAll("[data-open-herb]").forEach(el => {
      el.addEventListener("click", () => openHerbModal(el.dataset.openHerb));
    });
  }

  // ==================== DETAIL MODALS ====================
  function openModal(html) {
    document.getElementById("modal-body").innerHTML = html;
    document.getElementById("detail-modal").classList.remove("hidden");
  }

  function closeModal() {
    document.getElementById("detail-modal").classList.add("hidden");
  }

  function openRecipeModal(pillId) {
    const r = RECIPE_MAP.get(pillId);
    if (!r) return;
    const fl = FLAME_META[r.flame] || FLAME_META.any;
    const guide = computeThermalGuide(r);
    const tierInfo = TIER_MAP.get(r.tier);

    // Build alternative herbs for each trait requirement
    const traitAltBlocks = r.traitRequirements.map(req => {
      const tMeta = TRAIT_MAP.get(req.trait);
      const matches = DATA.herbs
        .filter(h => !h.toxic && (h.primaryTrait === req.trait || h.secondaryTrait === req.trait))
        .map(h => {
          const isPri = h.primaryTrait === req.trait;
          const mult = isPri ? 1.0 : 0.5;
          const mVal = h.potency * mult;
          const cVal = h.potency * 1.5 * mult;
          return {
            herb: h,
            isPri,
            mVal,
            cVal,
            mPct: Math.round((mVal / req.minPotency) * 100),
            cPct: Math.round((cVal / req.minPotency) * 100),
          };
        })
        .filter(x => x.cPct >= 15 || x.herb.tier >= r.tier - 1)
        .sort((a, b) => b.mVal - a.mVal || a.herb.tier - b.herb.tier)
        .slice(0, 6);

      return `
        <div style="margin-bottom:10px;">
          <div style="display:flex;align-items:center;gap:8px;margin-bottom:5px;">
            ${renderTraitTag(req.trait, `需要药力 ≥ ${Math.round(req.minPotency)}`)}
            <span class="pill-sub">${esc(tMeta?.desc || "")}</span>
          </div>
          <div class="alt-herb-grid">
            ${matches.map(x => `
              <div class="alt-herb-item" data-modal-herb="${esc(x.herb.id)}">
                ${renderIcon(x.herb, 22)}
                <div style="min-width:0;flex:1;">
                  <div style="font-weight:700;">${esc(x.herb.name)} <span class="pill-sub">${x.isPri ? "主性" : "辅性"}</span></div>
                  <div class="pill-sub">成熟 ${Math.round(x.mVal)} (${x.mPct}%) · 百年 ${Math.round(x.cVal)} (${x.cPct}%)</div>
                </div>
              </div>
            `).join("")}
          </div>
        </div>
      `;
    }).join("");

    const qOptions = DATA.qualityTiers.filter(q => q.id !== "FLAWED");

    const html = `
      <div class="detail-hero">
        <div class="detail-icon-lg">${renderIcon(r, 52)}</div>
        <div style="flex:1;">
          <h2 class="detail-title">
            ${esc(cleanPillName(r.name))}
            ${renderTierBadge(r.tier)}
            ${renderElementBadge(r.element)}
            ${r.rootWeightBonus > 0 ? `<span class="root-pill-tag">灵根 +${r.rootWeightBonus}</span>` : ""}
            ${r.isMutation ? `<span class="mutation-tag">异变天丹</span>` : ""}
          </h2>
          <div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center;">
            <span class="flame-tag">${fl.icon} ${fl.name}</span>
            ${renderThermalBadge(r.preferredThermal, `(${guide.pref.min}~${guide.pref.max > 0 ? "+" + guide.pref.max : guide.pref.max})`)}
            <span class="flame-tag">⏱ ${(r.brewTicks / 20).toFixed(0)}s</span>
            <span class="flame-tag">🏷 难度 ${tierInfo.tierPenalty || 0} · ${esc(tierInfo.plaque)} +${tierInfo.plaqueBonus}</span>
            ${renderDoseBadge(r.maxDoses)}
          </div>
        </div>
        <button class="mini-btn accent" id="modal-load-sim" style="padding:8px 14px;font-size:13px;">🔥 进炉模拟</button>
      </div>

      ${r.mutationResult ? `
        <div class="alert-box gold" style="margin-bottom:14px;">
          ✨ <strong>可异变：</strong>辅料投 <strong>${r.mutationRequiresCentury ? "百年" : ""}${esc(HERB_MAP.get(r.mutationCatalyst)?.name || r.mutationCatalyst)}</strong> → 六阶天品
          <a href="#" data-modal-recipe="${esc(r.mutationResult)}" style="color:inherit;font-weight:800;text-decoration:underline;">${esc(r.mutationResultName)}</a>（九霄 ≥3 针冷却减半）
        </div>
      ` : ""}

      ${r.isMutation ? `
        <div class="alert-box gold" style="margin-bottom:14px;">
          ✨ <strong>异变配方：</strong>以五阶
          <a href="#" data-modal-recipe="${esc(r.mutationSourcePill)}" style="color:inherit;font-weight:800;text-decoration:underline;">${esc(r.mutationSourceName)}</a>
          为主，辅料投 <strong>${r.mutationRequiresCentury ? "百年" : ""}${esc(HERB_MAP.get(r.mutationCatalyst)?.name || r.mutationCatalyst)}</strong> 成丹。
        </div>
      ` : ""}

      <div class="detail-block">
        <h3>📜 古方配方（必成 · 无杂气）</h3>
        <div class="sub-card">
          <div class="ing-list" style="margin-bottom:10px;">
            ${r.ingredients.map(id => renderIngredientChip(id)).join("")}
            ${r.isMutation && r.mutationCatalyst ? renderIngredientChip(r.mutationCatalyst, true) : ""}
          </div>
          <div style="font-size:13px;border-top:1px dashed var(--border);padding-top:8px;">
            <strong>🌡 调温：</strong>
            主温 <strong>${formatThermal(guide.mainSum)}</strong>，宜 <strong>${guide.pref.name}（${guide.pref.min}~${guide.pref.max > 0 ? "+" + guide.pref.max : guide.pref.max}）</strong>，
            推荐 <strong>${FLAME_META[guide.bestFlame].icon} ${FLAME_META[guide.bestFlame].name}</strong>（净温 <strong>${formatThermal(guide.bestNet)}</strong>）：
            ${guide.hitDirect
              ? `<span class="pos">★ 直接契合（+12），辅料投温和灵草即可。</span>`
              : `<span class="neg">需补药引调温：</span>
                 <div class="ing-list" style="margin-top:6px;">
                   ${guide.suggestedAux.length
                     ? guide.suggestedAux.map(x => `<span class="ing-chip" data-modal-herb="${esc(x.herb.id)}">${renderIcon(x.herb, 18)} ${esc(x.herb.name)} (${formatThermal(x.herb.thermal)} → 净${formatThermal(x.after)} ★)</span>`).join("")
                     : `<span class="pill-sub">可叠 2 株同向寒/热灵草（太阴净莲 -18 / 赤霄凤尾草 +18）调平。</span>`
                   }
                 </div>`
            }
          </div>
        </div>
      </div>

      <div class="detail-block">
        <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;margin-bottom:8px;">
          <h3 style="margin:0;">💊 丹效与成色换算</h3>
          <div class="seg-group" id="modal-eff-mode">
            <button class="seg-btn ${state.effectMode === "vanilla" ? "active" : ""}" data-m-eff="vanilla">${DATA.meta?.vanillaEffectsEnabled === false ? "即时直效" : "原版药效"}</button>
            <button class="seg-btn ${state.effectMode === "xianxia" ? "active" : ""}" data-m-eff="xianxia">✨ 修仙加成</button>
          </div>
        </div>
        <div class="sub-card">
          <div class="quality-tabs" id="modal-quality-tabs">
            ${qOptions.map((q, idx) => `<button class="q-btn ${idx === 1 ? "active" : ""}" data-q-idx="${idx}">${q.name} (${q.mult.toFixed(2)}×${q.amp ? ` +${q.amp}级` : ""})</button>`).join("")}
          </div>
          <div id="modal-effect-preview"></div>
        </div>
      </div>

      ${r.rootWeightBonus > 0 && CONCRETE_ELEMS.includes(r.element) ? `
      <div class="detail-block">
        <h3>⚖️ 灵根试吃换算（千分制）</h3>
        <div class="sub-card">
          <div class="pill-sub" style="margin-bottom:8px;">
            总分恒定 <strong>1000</strong>（<strong>&lt;100</strong> 视为杂质）；服丹先加权再归一化，随成色放大。
          </div>
          <div class="root-presets">
            <button class="mini-btn" data-root-preset="200,200,200,200,200">五灵根均分 (200×5)</button>
            <button class="mini-btn" data-root-preset="320,260,220,110,90">三灵根偏修</button>
            <button class="mini-btn" data-root-preset="460,120,280,80,60">冲刺双灵根</button>
            <button class="mini-btn" data-root-preset="680,110,80,70,60">冲刺天灵根</button>
          </div>
          <div class="root-calc-inputs" id="modal-root-inputs">
            ${CONCRETE_ELEMS.map((elId, idx) => {
              const e = ELEM_MAP.get(elId);
              const isTarget = elId === r.element;
              return `
                <div class="root-input-col ${isTarget ? "target" : ""}">
                  <label style="color:${e.color}">${e.icon} ${e.name}${isTarget ? " ★" : ""}</label>
                  <input type="number" min="0" max="1000" step="10" value="200" data-root-idx="${idx}" />
                </div>
              `;
            }).join("")}
          </div>
          <div id="modal-root-result"></div>
        </div>
      </div>
      ` : ""}

      <div class="detail-block">
        <h3>🌿 自由推演需求与替代灵草</h3>
        <div class="sub-card">
          <div class="pill-sub" style="margin-bottom:10px;">
            ${r.requiredElement
              ? `<strong>五行共鸣推演：</strong>≥${minDistinctMainsForTier(r.tier)} 味不同灵草（≥${Math.max(1, r.tier - 1)}阶），本命【${ELEM_MAP.get(r.requiredElement)?.name}】领衔且<strong>（本命+相生母+混元）≥75%</strong> 即可成丹。`
              : `<strong>药性推演：</strong>≥${minDistinctMainsForTier(r.tier)} 味不同灵草（≥${Math.max(1, r.tier - 1)}阶），凑齐下述药性（主100%/辅50%，百年1.5×）、总药力≤4×、辅料≥1株即可成丹。`
            }
          </div>
          ${traitAltBlocks}
        </div>
      </div>
    `;

    openModal(html);

    let modalQIdx = 1;
    let modalEffMode = state.effectMode;

    function updateEffectPreview() {
      const q = qOptions[modalQIdx] || qOptions[1];
      if (modalEffMode === "xianxia") {
        const xx = r.xianxia || { role: "修仙灵丹", danduBase: 0, stats: [] };
        const dd = Math.round((xx.danduBase || 0) * danduMultiplierFor(q));
        const chips = [
          `<span class="effect-chip xx-cult">🏷 定位：${esc(xx.role)}</span>`,
          ...(xx.stats || []).map(s => `<span class="effect-chip xx-${esc(s.kind || "buff")}">✨ ${esc(formatXianxiaStatText(s, q.mult))}</span>`),
          `<span class="effect-chip ${dd === 0 ? "xx-cleanse" : ""}">${dd === 0 ? "🌿 丹毒 +0（无垢）" : `☠️ 累积丹毒 +${dd}`}</span>`,
        ];
        document.getElementById("modal-effect-preview").innerHTML = `
          <div class="effect-pill-list">${chips.join("")}</div>
          <div class="pill-sub" style="margin-top:8px;">修仙联动参考（随成色 ${q.mult.toFixed(2)}× 放大，三纹 0 丹毒）· <strong>${q.name}</strong></div>
        `;
        return;
      }

      const eff = r.effects;
      const vanillaOn = DATA.meta?.vanillaEffectsEnabled !== false;
      const chips = [];
      if (eff.clearHarmful) chips.push(`<span class="effect-chip">✨ 清除所有负面状态</span>`);
      let bonusHeal = 0;
      const effChips = [];
      if (vanillaOn) {
        for (const e of eff.effects || []) {
          const rawTicks = e.scalesDuration ? Math.round(e.baseTicks * q.mult) : e.baseTicks;
          let rawAmp = e.baseAmp + (e.scalesAmp ? q.amp : 0);
          if (e.note && e.note.includes("精成及以上等级+1") && q.canonical >= 83) rawAmp += 1;
          if (e.note && e.note.includes("仅精成及以上") && q.canonical < 83) continue;
          const cl = clampVanillaEffect(e, rawTicks, rawAmp);
          bonusHeal += cl.extraHeal;
          effChips.push(`<span class="effect-chip">⚡ ${esc(e.name)} ${roman(cl.amp + 1)} · ${cl.durSec} 秒</span>`);
        }
      }
      if (eff.healBase > 0 || bonusHeal > 0) {
        const totalHp = eff.healBase * q.mult + bonusHeal;
        const hp = totalHp.toFixed(1).replace(/\.0$/, "");
        const hearts = (totalHp / 2).toFixed(1).replace(/\.0$/, "");
        chips.push(`<span class="effect-chip">❤️ 瞬间回复 ${hp} 点生命（${hearts} 颗心）</span>`);
      }
      chips.push(...effChips);
      if (!chips.length && !vanillaOn) {
        chips.push(`<span class="effect-chip">☯ 仅修仙联动生效（已停用原版药水）</span>`);
      }
      const doseNote = r.maxDoses > 0
        ? `限服 <strong>${r.maxDoses} 颗</strong>（高成色可补差）`
        : `无限服用`;
      document.getElementById("modal-effect-preview").innerHTML = `
        <div class="effect-pill-list">${chips.join("")}</div>
        <div class="pill-sub" style="margin-top:8px;"><strong>${q.name}</strong>（纯度 ${q.min}~${q.max} · ${q.trib}）· ${doseNote}</div>
      `;
    }
    function updateRootCalc() {
      const resBox = document.getElementById("modal-root-result");
      if (!resBox || !(r.rootWeightBonus > 0)) return;
      const targetIdx = CONCRETE_ELEMS.indexOf(r.element);
      if (targetIdx < 0) return;
      const q = qOptions[modalQIdx] || qOptions[1];
      const delta = Math.max(1, Math.round(r.rootWeightBonus * q.mult));
      const inputs = [...document.querySelectorAll("#modal-root-inputs input")];
      const raw5 = inputs.map(inp => Math.max(0, Number(inp.value) || 0));
      const beforeNorm = applySpiritRootBoost1000(raw5, targetIdx, 0);
      const afterNorm = applySpiritRootBoost1000(beforeNorm, targetIdx, delta);
      const beforeCls = classifySpiritRoot1000(beforeNorm);
      const afterCls = classifySpiritRoot1000(afterNorm);
      const targetElem = ELEM_MAP.get(r.element);

      resBox.innerHTML = `
        <div class="pill-sub" style="margin-bottom:8px;">
          当前档位 <strong>${q.name} (${q.mult.toFixed(2)}×)</strong>：服下 1 颗为 <strong style="color:${targetElem.color}">${targetElem.icon}${targetElem.name}系 +${delta} 权重分</strong>，再除以 ${1000 + delta} 归一化回 1000：
        </div>
        <div class="root-bar-list">
          ${CONCRETE_ELEMS.map((elId, i) => {
            const e = ELEM_MAP.get(elId);
            const b = beforeNorm[i];
            const a = afterNorm[i];
            const diff = a - b;
            const inactive = a < 100;
            return `
              <div class="root-bar-row">
                <span style="font-weight:700;color:${e.color}">${e.icon} ${e.name}</span>
                <div class="root-bar-track" title="红线为 100 分（10%）有效灵根门槛">
                  <div class="root-bar-fill" style="width:${(a / 10).toFixed(1)}%;background:${e.color};opacity:${inactive ? 0.38 : 1}"></div>
                  <div class="root-threshold-line"></div>
                </div>
                <span style="text-align:right;font-variant-numeric:tabular-nums;">
                  ${b} → <strong style="color:${inactive ? "var(--text-soft)" : e.color}">${a}</strong>
                  <span class="${diff > 0 ? "pos" : (diff < 0 ? "neg" : "pill-sub")}">(${diff >= 0 ? "+" + diff : diff})</span>
                  ${inactive ? `<span class="pill-sub">杂</span>` : ""}
                </span>
              </div>
            `;
          }).join("")}
        </div>
        <div class="root-verdict-banner">
          <span>服丹前：<strong style="color:${beforeCls.color}">${beforeCls.name}</strong></span>
          <span>➜ 服丹后：<strong style="color:${afterCls.color}">${afterCls.name}</strong></span>
        </div>
      `;
    }
    updateEffectPreview();
    updateRootCalc();

    document.querySelectorAll("#modal-root-inputs input").forEach(inp => {
      inp.oninput = () => updateRootCalc();
    });
    document.querySelectorAll("[data-root-preset]").forEach(btn => {
      btn.onclick = () => {
        const vals = btn.dataset.rootPreset.split(",").map(Number);
        document.querySelectorAll("#modal-root-inputs input").forEach((inp, i) => {
          inp.value = vals[i] ?? 200;
        });
        updateRootCalc();
      };
    });

    document.querySelectorAll("#modal-quality-tabs .q-btn").forEach(btn => {
      btn.onclick = () => {
        document.querySelectorAll("#modal-quality-tabs .q-btn").forEach(b => b.classList.remove("active"));
        btn.classList.add("active");
        modalQIdx = Number(btn.dataset.qIdx);
        updateEffectPreview();
        updateRootCalc();
      };
    });
    document.querySelectorAll("#modal-eff-mode .seg-btn").forEach(btn => {
      btn.onclick = () => {
        document.querySelectorAll("#modal-eff-mode .seg-btn").forEach(b => b.classList.remove("active"));
        btn.classList.add("active");
        modalEffMode = btn.dataset.mEff;
        setEffectMode(modalEffMode);
        updateEffectPreview();
      };
    });

    document.getElementById("modal-load-sim").onclick = () => {
      closeModal();
      loadRecipeIntoSimulator(r.pillId);
    };
    document.querySelectorAll("#modal-body [data-open-herb], #modal-body [data-modal-herb]").forEach(el => {
      el.onclick = () => openHerbModal(el.dataset.openHerb || el.dataset.modalHerb);
    });
    document.querySelectorAll("#modal-body [data-modal-recipe]").forEach(el => {
      el.onclick = (ev) => { ev.preventDefault(); openRecipeModal(el.dataset.modalRecipe); };
    });
  }

  function openHerbModal(herbId) {
    const h = HERB_MAP.get(herbId);
    if (!h) return;
    const usage = HERB_USAGE.get(h.id) || { exactRecipes: [], traitRecipes: [] };

    const auxParts = [];
    if (h.toxic) {
      auxParts.push(`☠️ 毒物杂质（扣 ${h.purityDelta} 纯度，≥2 份必废）`);
    } else if (h.canBeAux) {
      if (h.purityDelta) auxParts.push(`成色 ${h.purityDelta > 0 ? "+" : ""}${h.purityDelta}（百年 +4）`);
      if (h.speedDelta) auxParts.push(`耗时 ${h.speedDelta > 0 ? "+" : ""}${Math.round(h.speedDelta * 100)}%`);
      if (h.tribulationGuard) auxParts.push(`护劫减伤 +${Math.round(h.tribulationGuard * 100)}%`);
      if (h.bonusYield) auxParts.push(`增产 +${h.bonusYield} 颗`);
      if (auxParts.length === 0) auxParts.push("常规调温辅料");
    } else {
      auxParts.push("不可作有效辅料（扣 8 纯度）");
    }

    const html = `
      <div class="detail-hero">
        <div class="detail-icon-lg">${renderIcon(h, 52)}</div>
        <div style="flex:1;">
          <h2 class="detail-title">
            ${esc(h.name)}
            ${renderTierBadge(h.tier)}
            ${renderElementBadge(h.element)}
            ${renderThermalBadge(h.thermalBand, formatThermal(h.thermal))}
          </h2>
          <div style="display:flex;gap:6px;flex-wrap:wrap;align-items:center;">
            ${h.primaryTrait ? renderTraitTag(h.primaryTrait, "主性100%") : ""}
            ${h.secondaryTrait ? renderTraitTag(h.secondaryTrait, "辅性50%") : ""}
            ${h.plantStyle ? `<span class="flame-tag">🌱 ${esc(h.plantStyle)}</span>` : ""}
            ${h.aquatic ? `<span class="flame-tag">🌊 水面种植</span>` : ""}
            ${h.allowSoulSoil ? `<span class="flame-tag">🪦 灵魂土</span>` : ""}
            ${h.nightBloom ? `<span class="flame-tag">🌙 夜/末地绽放</span>` : ""}
          </div>
        </div>
        <button class="mini-btn accent" id="modal-put-sim">🔥 投入丹炉</button>
      </div>

      <div class="stat-grid">
        <div class="stat-box">
          <div class="s-lbl">药力（残 / 成 / 百）</div>
          <div class="s-val">${h.isSpiritHerb ? `${Math.round(h.potency * 0.6)} / ${h.potency} / ${Math.round(h.potency * 1.5)}` : `${h.potency}`}</div>
        </div>
        <div class="stat-box">
          <div class="s-lbl">辅料加成</div>
          <div class="s-val" style="font-size:13px;">${esc(auxParts.join(" · "))}</div>
        </div>
      </div>

      ${h.centuryCondition || h.distribution || h.lore ? `
        <div class="detail-block">
          <h3>📖 生态、产地与典籍</h3>
          <div class="sub-card">
            ${h.distribution ? `<div style="margin-bottom:6px;"><strong>🗺️ 产地获取：</strong>${esc(h.distribution)}</div>` : ""}
            ${h.centuryCondition ? `<div style="margin-bottom:6px;"><strong>✨ 百年条件：</strong>${esc(h.centuryCondition)}</div>` : ""}
            ${h.lore ? `<div class="pill-sub" style="font-size:13px;line-height:1.65;">${esc(h.lore)}</div>` : ""}
          </div>
        </div>
      ` : ""}

      <div class="detail-block">
        <h3>📜 古方主料 / 异变（${usage.exactRecipes.length} 味）</h3>
        <div class="sub-card">
          ${usage.exactRecipes.length
            ? `<div class="alt-herb-grid">${usage.exactRecipes.map(r => `
                <div class="alt-herb-item" data-modal-recipe="${esc(r.pillId)}">
                  ${renderIcon(r, 26)}
                  <div>
                    <div style="font-weight:700;">${esc(cleanPillName(r.name))} ${r.mutationCatalyst === h.id ? `<span class="mutation-tag">异变引子</span>` : ""}</div>
                    <div class="pill-sub">${r.tier}阶 · 宜${THERMAL_MAP.get(r.preferredThermal)?.name}</div>
                  </div>
                </div>
              `).join("")}</div>`
            : `<div class="pill-sub">未作古方固定主料</div>`
          }
        </div>
      </div>

      <div class="detail-block">
        <h3>🧪 推演适配（${usage.traitRecipes.length} 味）</h3>
        <div class="sub-card">
          ${usage.traitRecipes.length
            ? `<div class="alt-herb-grid">${usage.traitRecipes.slice(0, 18).map(item => `
                <div class="alt-herb-item" data-modal-recipe="${esc(item.recipe.pillId)}">
                  ${renderIcon(item.recipe, 24)}
                  <div style="min-width:0;flex:1;">
                    <div style="font-weight:700;">${esc(cleanPillName(item.recipe.name))} <span class="pill-sub">${item.recipe.tier}阶</span></div>
                    <div class="pill-sub">${item.matched.map(m => `${TRAIT_MAP.get(m.trait)?.name}(${m.role} ${m.maturePct}%${h.isSpiritHerb ? `/百${m.centuryPct}%` : ""})`).join(" · ")}</div>
                  </div>
                </div>
              `).join("")}</div>`
            : `<div class="pill-sub">无正统药性词条</div>`
          }
        </div>
      </div>
    `;

    openModal(html);

    document.getElementById("modal-put-sim").onclick = () => {
      closeModal();
      switchTab("simulator");
      addMaterialToSim(h.id, h.isSpiritHerb ? "main" : "aux");
    };
    document.querySelectorAll("#modal-body [data-modal-recipe]").forEach(el => {
      el.onclick = () => openRecipeModal(el.dataset.modalRecipe);
    });
  }

  // ==================== TAB 3: 1:1 ALCHEMY SIMULATOR ====================
  function minDistinctMainsForTier(tier) {
    if (tier <= 2) return 2;
    if (tier <= 4) return 3;
    if (tier <= 6) return 4;
    return 5;
  }

  function minSpiritRootPotencyForTier(tier) {
    const std = TIER_MAP.get(tier)?.potency || 10;
    const mult = tier === 1 ? 2.0 : (tier <= 4 ? 1.6 : (tier <= 6 ? 2.2 : 2.8));
    return mult * std;
  }

  function findNearestColdShiftRecipe(origRecipe, mainSlots) {
    const origPot = origRecipe.traitRequirements.reduce((a, x) => a + x.minPotency, 0);
    const mainTraits = new Set();
    for (const s of mainSlots) {
      if (s.herb.primaryTrait) mainTraits.add(s.herb.primaryTrait);
      if (s.herb.secondaryTrait) mainTraits.add(s.herb.secondaryTrait);
    }
    let best = null;
    let bestScore = Infinity;
    for (const cand of DATA.recipes) {
      if (cand.isMutation) continue;
      if (cand.preferredThermal !== "overcooled" && cand.preferredThermal !== "cool") continue;
      const tierDiff = Math.abs(cand.tier - origRecipe.tier);
      const candPot = cand.traitRequirements.reduce((a, x) => a + x.minPotency, 0);
      const potDiff = Math.abs(candPot - origPot) / Math.max(1, origPot);
      let shared = 0;
      for (const req of cand.traitRequirements) {
        if (mainTraits.has(req.trait)) shared++;
      }
      const score = tierDiff * 100 + potDiff * 10 - shared * 2.5 + (cand.preferredThermal === "overcooled" ? -0.5 : 0);
      if (score < bestScore) {
        bestScore = score;
        best = cand;
      }
    }
    return best || origRecipe;
  }

  function loadRecipeIntoSimulator(pillId) {
    const r = RECIPE_MAP.get(pillId);
    if (!r) return;
    const guide = computeThermalGuide(r);
    state.sim.mains = [null, null, null, null, null];
    state.sim.aux = [null, null];
    r.ingredients.slice(0, 5).forEach((id, i) => {
      state.sim.mains[i] = { id, maturityIdx: 0 };
    });
    if (r.isMutation && r.mutationCatalyst) {
      state.sim.aux[0] = { id: r.mutationCatalyst, maturityIdx: r.mutationRequiresCentury ? 1 : 0 };
    } else if (!guide.hitDirect && guide.suggestedAux.length > 0) {
      state.sim.aux[0] = { id: guide.suggestedAux[0].herb.id, maturityIdx: 0 };
    } else {
      const fallbackAux = guide.neutralAux[0]?.herb?.id || "aewcys_alchemy:nectar_moss";
      state.sim.aux[0] = { id: fallbackAux, maturityIdx: 0 };
    }
    state.sim.flame = guide.bestFlame;
    state.sim.plaqueTier = Math.max(state.sim.plaqueTier, r.tier);
    switchTab("simulator");
  }

  function addMaterialToSim(itemId, forceTarget = null) {
    const target = forceTarget || state.sim.pickerTarget;
    const arr = target === "main" ? state.sim.mains : state.sim.aux;
    const emptyIdx = arr.findIndex(x => x === null);
    if (emptyIdx === -1) {
      // replace last slot if full
      arr[arr.length - 1] = { id: itemId, maturityIdx: 0 };
    } else {
      arr[emptyIdx] = { id: itemId, maturityIdx: 0 };
    }
    renderSimulator();
  }

  function evaluateSimulation() {
    const sim = state.sim;
    const cauldron = CAULDRON_MAP.get(sim.cauldron);
    const ordinaryLit = sim.flame === "ordinary" || sim.flame === "dual";
    const soulLit = sim.flame === "soul" || sim.flame === "dual";

    const mainSlots = sim.mains.filter(Boolean).map(s => ({
      ...s,
      herb: HERB_MAP.get(s.id),
      mat: MATURITY_CYCLE[s.maturityIdx],
    })).filter(x => x.herb);

    const auxSlots = sim.aux.filter(Boolean).map(s => ({
      ...s,
      herb: HERB_MAP.get(s.id),
      mat: MATURITY_CYCLE[s.maturityIdx],
    })).filter(x => x.herb);

    // 1. Trait & Five-Element totals for main slots
    const traitTotals = {};
    const mainElemWeights = {};
    let hasPrimordialMain = false;
    let primordialWeight = 0;
    let baseEffectiveSum = 0;
    let totalTraitPotency = 0;
    let hasToxicMain = false;
    for (const s of mainSlots) {
      if (s.herb.toxic) hasToxicMain = true;
      const eff = s.herb.potency * (s.herb.isSpiritHerb ? s.mat.mult : 1.0);
      baseEffectiveSum += eff;
      if (eff > 0) {
        const el = s.herb.element || "none";
        if (el === "primordial") {
          hasPrimordialMain = true;
          primordialWeight += eff;
        } else if (CONCRETE_ELEMS.includes(el)) {
          mainElemWeights[el] = (mainElemWeights[el] || 0) + eff;
        }
      }
      if (s.herb.primaryTrait) {
        traitTotals[s.herb.primaryTrait] = (traitTotals[s.herb.primaryTrait] || 0) + eff;
        totalTraitPotency += eff;
      }
      if (s.herb.secondaryTrait) {
        const sec = eff * 0.5;
        traitTotals[s.herb.secondaryTrait] = (traitTotals[s.herb.secondaryTrait] || 0) + sec;
        totalTraitPotency += sec;
      }
    }
    const maxMainElemW = Math.max(0, ...Object.values(mainElemWeights));

    // 2. Match against all non-mutation recipes (exact port of AlchemyRecipe + AlchemyFurnaceBlockEntity.isBetterMatch)
    const baseRecipes = DATA.recipes.filter(r => !r.isMutation);
    const distinctMainCount = new Set(mainSlots.map(s => s.id)).size;
    const hasDuplicateMainSlot = distinctMainCount !== mainSlots.length;
    const candidates = [];
    let overloadedCandidate = null;
    let lowTierFillerBlocked = null;

    if (!hasDuplicateMainSlot) {
      for (const r of baseRecipes) {
        if (distinctMainCount < minDistinctMainsForTier(r.tier)) continue;
        let matchMode = null;
        let impurityPenalty = 0;

        // Exact bijection check
        if (mainSlots.length === r.ingredients.length) {
          const have = mainSlots.map(s => s.id).sort();
          const need = [...r.ingredients].sort();
          if (have.every((v, i) => v === need[i])) {
            matchMode = "EXACT";
          }
        }

        // Deduction fallback (Five-Element Origin Resonance for Root Pills, Trait Deduction for Functional Pills)
        if (!matchMode && !hasToxicMain && mainSlots.length > 0) {
          const minAllowedHerbTier = Math.max(1, r.tier - 1);
          const hasTooLowHerb = mainSlots.some(s => s.herb.tier < minAllowedHerbTier);

          if (r.requiredElement && CONCRETE_ELEMS.includes(r.requiredElement)) {
            const hasReqEl = mainSlots.some(s => s.herb.element === r.requiredElement);
            const totalElemPot = primordialWeight + Object.values(mainElemWeights).reduce((a, b) => a + b, 0);
            let compatPot = primordialWeight;
            for (const [el, w] of Object.entries(mainElemWeights)) {
              if (elemResonates(el, r.requiredElement)) compatPot += w;
            }
            const ratio = totalElemPot > 0 ? compatPot / totalElemPot : 0;
            const tierStd = TIER_MAP.get(r.tier)?.potency || 10;
            const minRootPot = minSpiritRootPotencyForTier(r.tier);
            const maxRootPot = tierStd * 8.0;
            const elemOk = (hasReqEl || hasPrimordialMain)
              && (hasPrimordialMain || (mainElemWeights[r.requiredElement] || 0) + 0.01 >= maxMainElemW)
              && ratio + 0.001 >= 0.75;
            if (elemOk && baseEffectiveSum + 0.01 >= minRootPot && baseEffectiveSum <= maxRootPot + 0.01) {
              if (hasTooLowHerb) {
                lowTierFillerBlocked = r;
              } else {
                matchMode = "TRAIT_DEDUCTION";
                impurityPenalty = Math.max(0, Math.min(8, Math.round(Math.max(0, 1.0 - ratio) * 24)));
              }
            }
          } else if (r.traitRequirements.length > 0) {
            const reqSet = new Set();
            let reqSum = 0;
            let traitsOk = true;
            for (const req of r.traitRequirements) {
              reqSet.add(req.trait);
              reqSum += req.minPotency;
              if ((traitTotals[req.trait] || 0) + 0.001 < req.minPotency) {
                traitsOk = false;
                break;
              }
            }
            if (traitsOk) {
              if (hasTooLowHerb) {
                lowTierFillerBlocked = r;
              } else if (reqSum > 0 && totalTraitPotency > reqSum * 4.0 + 0.01) {
                overloadedCandidate = r;
              } else {
                matchMode = "TRAIT_DEDUCTION";
                let unrelated = 0;
                for (const [k, v] of Object.entries(traitTotals)) {
                  if (!reqSet.has(k)) unrelated += v;
                }
                if (totalTraitPotency > 0) {
                  const ratio = unrelated / totalTraitPotency;
                  if (ratio > 0.55) {
                    impurityPenalty = Math.max(12, Math.min(20, Math.round(12 + ((ratio - 0.55) / 0.45) * 8)));
                  } else if (ratio > 0.35) {
                    impurityPenalty = Math.max(3, Math.min(8, Math.round(3 + ((ratio - 0.35) / 0.20) * 5)));
                  }
                }
              }
            }
          }
        }

        if (matchMode) {
          const flameOk = r.flame === "any" ? (ordinaryLit || soulLit)
            : r.flame === "ordinary" ? ordinaryLit
            : r.flame === "soul" ? soulLit
            : (ordinaryLit && soulLit);
          const totalReqPot = r.traitRequirements.reduce((acc, x) => acc + x.minPotency, 0);
          candidates.push({ recipe: r, matchMode, impurityPenalty, flameOk, totalReqPot });
        }
      }
    }

    candidates.sort((a, b) => {
      const ae = a.matchMode === "EXACT" ? 1 : 0;
      const be = b.matchMode === "EXACT" ? 1 : 0;
      if (ae !== be) return be - ae;
      if (a.recipe.tier !== b.recipe.tier) return b.recipe.tier - a.recipe.tier;
      if (ae) {
        if (a.recipe.ingredients.length !== b.recipe.ingredients.length) return b.recipe.ingredients.length - a.recipe.ingredients.length;
      } else {
        const aReq = a.recipe.requiredElement ? 1 : 0;
        const bReq = b.recipe.requiredElement ? 1 : 0;
        if (aReq !== bReq) return aReq - bReq;
        if (a.recipe.traitRequirements.length !== b.recipe.traitRequirements.length) return b.recipe.traitRequirements.length - a.recipe.traitRequirements.length;
        if (Math.abs(a.totalReqPot - b.totalReqPot) > 0.01) return b.totalReqPot - a.totalReqPot;
      }
      if (a.flameOk !== b.flameOk) return (b.flameOk ? 1 : 0) - (a.flameOk ? 1 : 0);
      return a.impurityPenalty - b.impurityPenalty;
    });

    const best = candidates[0] || null;

    // 3. Thermal evaluation
    const allSlots = [...mainSlots, ...auxSlots];
    const herbThermalSum = allSlots.reduce((acc, s) => acc + s.herb.thermal, 0);
    const mainThermalSum = mainSlots.reduce((acc, s) => acc + s.herb.thermal, 0);
    const flameOffset = (ordinaryLit && soulLit) ? 0 : (ordinaryLit ? 6 : (soulLit ? -6 : 0));
    const rawNet = herbThermalSum + flameOffset + cauldron.thermalOffset;
    const netThermal = Math.max(-25, Math.min(25, rawNet));
    const thermalState = thermalBandOf(netThermal);
    const preferredThermal = best ? best.recipe.preferredThermal : "balanced";
    const stepDistance = Math.abs(thermalBandOrdinal(thermalState) - thermalBandOrdinal(preferredThermal));

    // 4. Aux summary (port of AuxiliaryEvaluator.evaluate)
    let normalPos = 0, centuryExt = 0, negPur = 0, speedDelta = 0, tribGuard = 0, bonusYield = 0, posTypes = 0, toxicAux = 0;
    for (const s of auxSlots) {
      const h = s.herb;
      if (h.toxic) {
        toxicAux++;
        negPur += h.purityDelta;
        speedDelta += h.speedDelta;
        tribGuard += h.tribulationGuard;
        bonusYield += h.bonusYield;
        continue;
      }
      if (!h.canBeAux) { negPur -= 8; continue; }
      posTypes++;
      if (h.purityDelta >= 0) normalPos += h.purityDelta; else negPur += h.purityDelta;
      if (h.isSpiritHerb && s.mat.id === "century") centuryExt += 4;
      else if (h.isSpiritHerb && s.mat.id === "damaged") negPur -= 4;
      speedDelta += h.speedDelta;
      tribGuard += h.tribulationGuard;
      bonusYield += h.bonusYield;
    }
    let auxPurity = Math.min(6, normalPos) + Math.min(10, centuryExt) + negPur;
    if (ordinaryLit && soulLit && posTypes >= 1) auxPurity += 2;
    if (posTypes >= 2) { auxPurity += 1; tribGuard += 0.08; }
    const ruinedByAux = toxicAux >= 2 || (toxicAux >= 1 && posTypes === 0 && auxPurity <= -28);
    const hasValidCatalyst = posTypes >= 1;
    const auxSpeedMult = Math.max(0.60, Math.min(1.40, 1.0 + speedDelta));
    tribGuard = Math.max(0, Math.min(0.65, tribGuard));
    bonusYield = Math.min(2, bonusYield);

    // 5. Purity breakdown (port of currentQuality with progressive tierDifficultyPenalty & condense attrition)
    const warnings = [];
    if (hasDuplicateMainSlot) {
      warnings.push("同材叠槽禁忌：主料槽不可将同一种灵草拆分塞入多格凑味数，每格主料须为不同灵草！");
    } else if (mainSlots.length > 0 && distinctMainCount < 2) {
      warnings.push("药气孤寡：1 株灵草无法独立成丹！1~2阶需≥2味、3~4阶需≥3味、5~6阶需≥4味、7阶需满5味不同主料。");
    } else if (!best && lowTierFillerBlocked) {
      warnings.push(`药力虚浮难承：自由推演「${cleanPillName(lowTierFillerBlocked.name)}」(${lowTierFillerBlocked.tier}阶) 不可混入低于 ${Math.max(1, lowTierFillerBlocked.tier - 1)} 阶的低阶灵草凑数！`);
    } else if (!best && overloadedCandidate) {
      warnings.push(`药力过载反噬：当前总药力超过「${cleanPillName(overloadedCandidate.name)}」承载上限（4.0×），低阶丹基难以承载而溃散！`);
    } else if (!best && mainSlots.length >= 2) {
      warnings.push("炉内药液浑浊：主料药力尚未达标、缺少关键辅相药性，或五行杂驳冲撞未能凝结丹基。");
    }
    let charred = false;
    if (cauldron.id === "LIHUO_CRIMSON") {
      if (allSlots.some(s => s.herb.thermal <= -6 || (s.herb.isSpiritHerb && s.mat.id === "damaged"))) {
        charred = true;
        warnings.push("离火赤金炉烈焰过盛：寒/冷药材或残株入炉瞬间炭化！");
      }
    }
    if (cauldron.id === "XUANBING_JADE" && !soulLit) {
      warnings.push("玄冰寒玉鼎必须点燃「魂火」并配合炉周寒冰/寒冷群系方可开炉！");
    }
    if (best && !hasValidCatalyst) {
      warnings.push("第二段缺少药引：必须投入至少 1 味非毒物药引收束药气并调温，否则强行封窗必成焦糊废丹！");
    }

    const isXuanbingColdShift = Boolean(best && cauldron.id === "XUANBING_JADE" && thermalState === "overcooled" && stepDistance >= 2 && hasValidCatalyst && !ruinedByAux);
    let coldShiftedPill = null;
    let purity = 58;
    const breakdown = [{ label: "丹炉基础纯度", val: 58 }];

    if (best && !charred && hasValidCatalyst) {
      if (!best.flameOk) {
        warnings.push(`火源不符：${cleanPillName(best.recipe.name)} 需要「${FLAME_META[best.recipe.flame].name}」方可成功凝丹！`);
      }

      if (stepDistance >= 2 && !isXuanbingColdShift) {
        purity = 0;
        breakdown.push({ label: `温性失稳（偏离 ${stepDistance} 档 → 药气冲散必废丹）`, val: -58 });
        warnings.push(`温性偏离 ${stepDistance} 档触发成丹红线：凝丹失败化为焦糊废丹并磨损炉体！`);
      } else if (isXuanbingColdShift) {
        coldShiftedPill = findNearestColdShiftRecipe(best.recipe, mainSlots);
        purity = Math.max(40, Math.min(55, 45 + Math.max(0, Math.trunc(auxPurity / 2))));
        breakdown.length = 0;
        breakdown.push({ label: `玄冰寒玉鼎 · 过寒降变（0 损炉 → ${cleanPillName(coldShiftedPill.name)}）`, val: purity });
        warnings.push(`玄冰过寒触发寒滞降变：不炸炉，自动转为最相近寒/冷丹「${cleanPillName(coldShiftedPill.name)}」，药效折损至 0.80×！`);
      } else {
        // Thermal delta (+12 ideal, -15 one step off; Xuanbing overcooled on COOL gets +4)
        let thermDelta = stepDistance === 0 ? 12 : -15;
        if (cauldron.id === "XUANBING_JADE" && thermalState === "overcooled") {
          thermDelta = Math.max(4, thermDelta);
          breakdown.push({ label: "玄冰凝寒亲和（0 损炉）", val: thermDelta });
        } else {
          breakdown.push({ label: `温性契合（${THERMAL_MAP.get(thermalState).name} vs 宜${THERMAL_MAP.get(preferredThermal).name}）`, val: thermDelta });
        }
        purity += thermDelta;

        // Main maturity delta
        const avgMult = mainSlots.reduce((a, s) => a + (s.herb.isSpiritHerb ? s.mat.mult : 1.0), 0) / Math.max(1, mainSlots.length);
        let matDelta = avgMult >= 1.0 ? Math.round((avgMult - 1.0) * 28) : Math.round((avgMult - 1.0) * 35);
        if (cauldron.id === "XUANBING_JADE" && matDelta < 0) {
          matDelta = Math.round(matDelta * 0.5);
        }
        purity += matDelta;
        breakdown.push({ label: `主料平均成熟度 (${avgMult.toFixed(2)}×)`, val: matDelta });

        // Ancient formula +4 resonance
        if (best.matchMode === "EXACT") {
          purity += 4;
          breakdown.push({ label: "经典古方共鸣加成", val: 4 });
        }

        // Five-Element positive generating/matching resonance (+3 purity, zero counter penalty)
        if (hasFiveElementResonance(best.recipe, allSlots)) {
          purity += 3;
          const elMeta = ELEM_MAP.get(best.recipe.element);
          breakdown.push({ label: `五行相生/相合共鸣（${elMeta ? elMeta.icon + elMeta.name : ""}）`, val: 3 });
        }

        // Progressive tier difficulty penalty + Plaque bonus
        const tierPenalty = TIER_MAP.get(best.recipe.tier)?.tierPenalty || 0;
        if (tierPenalty !== 0) {
          purity += tierPenalty;
          breakdown.push({ label: `${best.recipe.tier}阶丹基凝练难度`, val: tierPenalty });
        }
        const validPlaque = sim.plaqueTier >= best.recipe.tier;
        if (validPlaque) {
          const plaqueDelta = TIER_MAP.get(sim.plaqueTier).plaqueBonus;
          purity += plaqueDelta;
          breakdown.push({ label: `${sim.plaqueTier}阶丹方牌悬炉`, val: plaqueDelta });
        }

        // Lihuo yang bonus
        if (cauldron.id === "LIHUO_CRIMSON" && mainThermalSum >= 0 && (thermalState === "balanced" || thermalState === "warm")) {
          purity += 4;
          breakdown.push({ label: "离火赤金炉 · 阳丹稳态加成", val: 4 });
        }

        // Aux delta
        if (auxSlots.length > 0) {
          purity += auxPurity;
          breakdown.push({ label: "药引/辅料提纯与双火/多辅共鸣", val: auxPurity });
        }

        // Deduction impurity
        if (best.impurityPenalty > 0) {
          purity -= best.impurityPenalty;
          breakdown.push({ label: "自由推演杂气扣除", val: -best.impurityPenalty });
        }

        // Jiuxiao thunder quench
        if (cauldron.id === "JIUXIAO_THUNDER" && sim.spires > 0) {
          if (best.recipe.tier >= 3 || purity >= 85) {
            const spireBonus = [0, 6, 12, 18, 24][sim.spires];
            purity += spireBonus;
            breakdown.push({ label: `九霄引雷阵淬火 (${sim.spires} 有效针)`, val: spireBonus });
          } else {
            breakdown.push({ label: "九霄引雷阵（低阶非劫丹 0 加成）", val: 0 });
          }
        }

        // 1-step thermal offset hard cap at REFINED (90) — cannot trigger tribulation
        if (stepDistance === 1 && purity > 90) {
          breakdown.push({ label: "偏温 1 档封顶「精成」(90，不引天劫)", val: 90 - purity });
          purity = 90;
        }

        // Finalize bounds per cauldron
        if (cauldron.id === "XUANBING_JADE") {
          if (!ruinedByAux) purity = Math.max(50, Math.min(95, purity));
        } else {
          purity = Math.max(5, Math.min(cauldron.maxPurity, purity));
        }
      }
    }

    const flawed = !best || charred || ruinedByAux || !hasValidCatalyst || (stepDistance >= 2 && !isXuanbingColdShift) || purity <= 25;
    let qTier = DATA.qualityTiers[0];
    if (!flawed) {
      qTier = DATA.qualityTiers.find(q => purity >= q.min && purity <= q.max) || DATA.qualityTiers[DATA.qualityTiers.length - 1];
    }

    // Check mutation (disabled on cold-shift; respects mutationRequiresCentury)
    let mutatedPill = null;
    if (best && !flawed && !isXuanbingColdShift && best.recipe.mutationCatalyst && best.recipe.mutationResult) {
      const catSlot = auxSlots.find(s => s.id === best.recipe.mutationCatalyst);
      if (catSlot) {
        if (best.recipe.mutationRequiresCentury && catSlot.mat.id !== "century") {
          warnings.push(`异变引子火候不足：触发「${esc(best.recipe.mutationResultName)}」异变须投入【百年】品相的${esc(catSlot.herb.name)}！`);
        } else {
          mutatedPill = RECIPE_MAP.get(best.recipe.mutationResult);
        }
      }
    }

    // Two-layer per-pill condense success rate
    let condenseRate = 0.0;
    if (!flawed && best) {
      const effTier = (coldShiftedPill || mutatedPill || best.recipe).tier;
      if (isXuanbingColdShift) {
        condenseRate = 1.0;
      } else if (cauldron.id === "XUANBING_JADE") {
        condenseRate = qTier.id === "COARSE" ? 0.78 : 1.0;
      } else if (purity >= 70) {
        condenseRate = 1.0;
      } else if (qTier.id === "STANDARD") {
        condenseRate = effTier <= 2 ? 0.90 : (effTier <= 5 ? 0.80 : 0.70);
      } else {
        condenseRate = 0.55;
      }
    }

    // Cold specialization boost or overcooled cold-shift discount on Xuanbing
    let coldBoost = 1.0;
    if (best && !flawed && cauldron.id === "XUANBING_JADE") {
      if (isXuanbingColdShift) {
        coldBoost = 0.80;
      } else if (best.recipe.preferredThermal === "cool" || best.recipe.preferredThermal === "overcooled") {
        const t = Math.max(0, Math.min(1, (purity - 40) / (95 - 40)));
        coldBoost = 1.10 + t * 0.70;
      }
    }

    // Brew time
    let brewSec = 0;
    if (best) {
      const cMult = cauldron.id === "XUANBING_JADE" && sim.coldTier >= 2 ? 1.45 : cauldron.brewMult;
      brewSec = (best.recipe.brewTicks * cMult * auxSpeedMult) / 20;
    }

    return {
      cauldron,
      best,
      candidates,
      mutatedPill,
      coldShiftedPill,
      isXuanbingColdShift,
      traitTotals,
      totalTraitPotency,
      netThermal,
      thermalState,
      preferredThermal,
      stepDistance,
      purity,
      flawed,
      qTier,
      breakdown,
      warnings,
      brewSec,
      condenseRate,
      tribGuard,
      bonusYield,
      coldBoost,
      mainSlots,
      auxSlots,
    };
  }

  function renderSimulator() {
    const sim = state.sim;
    // Cauldron picker
    const cPick = document.getElementById("sim-cauldron-picker");
    cPick.innerHTML = DATA.cauldrons.map(c => `
      <div class="cauldron-opt ${sim.cauldron === c.id ? "active" : ""}" data-cauldron="${c.id}">
        ${c.icon ? `<img class="pixel-icon" src="${c.icon}" width="32" height="32" alt="${esc(c.name)}" />` : "🏺"}
        <div class="c-name">${esc(c.name)}</div>
        <div class="c-role">${esc(c.role)}</div>
      </div>
    `).join("");
    cPick.querySelectorAll(".cauldron-opt").forEach(el => {
      el.onclick = () => {
        sim.cauldron = el.dataset.cauldron;
        if (sim.cauldron === "XUANBING_JADE" && sim.flame === "ordinary") sim.flame = "soul";
        renderSimulator();
      };
    });

    // Conditional boxes
    document.getElementById("sim-jiuxiao-box").classList.toggle("hidden", sim.cauldron !== "JIUXIAO_THUNDER");
    document.getElementById("sim-xuanbing-box").classList.toggle("hidden", sim.cauldron !== "XUANBING_JADE");
    document.getElementById("sim-spires").value = sim.spires;
    document.getElementById("sim-spires-val").textContent = sim.spires;
    document.getElementById("sim-plaque").value = sim.plaqueTier;

    document.querySelectorAll("#sim-flame-picker .seg-btn").forEach(b => {
      b.classList.toggle("active", b.dataset.flame === sim.flame);
    });
    document.querySelectorAll("#sim-cold-tier-picker .seg-btn").forEach(b => {
      b.classList.toggle("active", Number(b.dataset.cold) === sim.coldTier);
    });

    // Main & Aux slots
    function renderSlot(slot, idx, group) {
      if (!slot) {
        return `<div class="sim-slot" data-slot-group="${group}" data-slot-idx="${idx}">
          <span style="font-size:20px;opacity:0.35;">＋</span>
          <span class="slot-sub">${group === "main" ? `主料槽 ${idx + 1}` : `辅料槽 ${idx + 1}`}</span>
        </div>`;
      }
      const h = HERB_MAP.get(slot.id);
      const mat = MATURITY_CYCLE[slot.maturityIdx];
      const iconItem = (mat.id === "century" && h.centuryIcon) ? { ...h, icon: h.centuryIcon } : h;
      return `
        <div class="sim-slot filled" data-slot-detail="${esc(h.id)}" title="点击查看「${esc(h.name)}」详细信息与可炼丹方">
          <button class="slot-rm" data-rm-group="${group}" data-rm-idx="${idx}" title="移除">✕</button>
          ${renderIcon(iconItem, 34)}
          <div class="slot-name">${esc(h.name)}</div>
          <div class="slot-sub">寒热 ${formatThermal(h.thermal)}</div>
          ${h.isSpiritHerb
            ? `<button class="mat-toggle ${mat.cls}" data-mat-group="${group}" data-mat-idx="${idx}" title="点击切换成熟度">${mat.label}</button>`
            : `<span class="slot-sub" style="margin-top:4px;">药力 ${h.potency}</span>`
          }
        </div>
      `;
    }

    document.getElementById("sim-main-slots").innerHTML = sim.mains.map((s, i) => renderSlot(s, i, "main")).join("");
    document.getElementById("sim-aux-slots").innerHTML = sim.aux.map((s, i) => renderSlot(s, i, "aux")).join("");

    document.querySelectorAll("[data-slot-detail]").forEach(el => {
      el.onclick = () => openHerbModal(el.dataset.slotDetail);
    });
    document.querySelectorAll("[data-rm-group]").forEach(btn => {
      btn.onclick = (ev) => {
        ev.stopPropagation();
        const arr = btn.dataset.rmGroup === "main" ? sim.mains : sim.aux;
        arr[Number(btn.dataset.rmIdx)] = null;
        renderSimulator();
      };
    });
    document.querySelectorAll("[data-mat-group]").forEach(btn => {
      btn.onclick = (ev) => {
        ev.stopPropagation();
        const arr = btn.dataset.matGroup === "main" ? sim.mains : sim.aux;
        const slot = arr[Number(btn.dataset.matIdx)];
        if (slot) slot.maturityIdx = (slot.maturityIdx + 1) % MATURITY_CYCLE.length;
        renderSimulator();
      };
    });
    document.querySelectorAll(".sim-slot:not(.filled)").forEach(el => {
      el.onclick = () => {
        sim.pickerTarget = el.dataset.slotGroup;
        renderSimulatorPicker();
      };
    });

    renderSimulatorPicker();
    renderSimulatorOutput();
  }

  function renderSimulatorPicker() {
    const sim = state.sim;
    document.getElementById("sim-target-slot-hint").textContent =
      sim.pickerTarget === "main" ? "点灵草填入【主料槽】" : "点灵草填入【辅料槽】";
    document.querySelectorAll("#sim-mat-mode .seg-btn").forEach(b => {
      b.classList.toggle("active", b.dataset.target === sim.pickerTarget);
    });

    const tierEl = document.getElementById("sim-mat-tier-filter");
    tierEl.innerHTML = [
      `<button class="chip ${sim.pickerTier === 0 ? "active" : ""}" data-t="0">全阶灵草</button>`,
      ...DATA.tiers.map(t => `<button class="chip ${sim.pickerTier === t.level ? "active" : ""}" data-t="${t.level}">${t.level}阶</button>`),
    ].join("");
    tierEl.querySelectorAll(".chip").forEach(b => {
      b.onclick = () => { sim.pickerTier = Number(b.dataset.t); renderSimulatorPicker(); };
    });

    const q = sim.pickerSearch.trim().toLowerCase();
    const list = DATA.herbs.filter(h => {
      if (sim.pickerTier === -1 && h.isSpiritHerb) return false;
      if (sim.pickerTier > 0 && (!h.isSpiritHerb || h.tier !== sim.pickerTier)) return false;
      if (q) {
        const hay = `${h.name} ${h.primaryTrait ? TRAIT_MAP.get(h.primaryTrait)?.name : ""} ${h.secondaryTrait ? TRAIT_MAP.get(h.secondaryTrait)?.name : ""}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });

    const listEl = document.getElementById("sim-mat-list");
    listEl.innerHTML = list.map(h => `
      <button class="sim-mat-item" data-pick-id="${esc(h.id)}">
        ${renderIcon(h, 24)}
        <div style="min-width:0;flex:1;">
          <div class="m-name">${esc(h.name)} ${h.element && h.element !== "none" ? `<span style="color:${ELEM_MAP.get(h.element)?.color};font-size:11px;">[${ELEM_MAP.get(h.element)?.name}]</span>` : ""}</div>
          <div class="m-meta">${formatThermal(h.thermal)} · ${h.primaryTrait ? TRAIT_MAP.get(h.primaryTrait).name : "无性"}</div>
        </div>
      </button>
    `).join("");
    listEl.querySelectorAll(".sim-mat-item").forEach(b => {
      b.onclick = () => addMaterialToSim(b.dataset.pickId);
    });
  }

  function renderSimulatorOutput() {
    const res = evaluateSimulation();
    const outEl = document.getElementById("sim-output-panel");

    if (res.mainSlots.length === 0) {
      outEl.innerHTML = `
        <div class="panel-header"><h2>推演结果</h2></div>
        <div class="empty-state">
          投入 <strong>1~5 味主料</strong>，或在丹方页点 <strong>「进炉」</strong> 载入。<br/>
          <span class="pill-sub">算法与模组丹炉完全一致。</span>
        </div>
      `;
      return;
    }

    const displayPill = res.coldShiftedPill || res.mutatedPill || (res.best ? res.best.recipe : null);
    const charredIcon = DATA.extraIcons.charred_pill ? `<img class="pixel-icon" src="${DATA.extraIcons.charred_pill}" width="44" height="44" />` : "🌑";

    // Thermal needle position: -25 -> 0%, +25 -> 100%
    const needlePct = ((res.netThermal + 25) / 50) * 100;
    const segWidths = [20, 20, 22, 20, 18]; // [-25..-16]=10, [-15..-6]=10, [-5..+5]=11, [+6..+15]=10, [+16..+25]=10 -> ~20/20/22/20/18

    // Trait bars
    const traitKeys = new Set([
      ...Object.keys(res.traitTotals),
      ...(res.best ? res.best.recipe.traitRequirements.map(x => x.trait) : []),
    ]);
    const traitBarsHtml = [...traitKeys].map(tid => {
      const tMeta = TRAIT_MAP.get(tid);
      const actual = Math.round(res.traitTotals[tid] || 0);
      const req = res.best ? res.best.recipe.traitRequirements.find(x => x.trait === tid) : null;
      const pct = req ? Math.min(100, Math.round((actual / req.minPotency) * 100)) : 100;
      return `
        <div class="trait-bar-row">
          <div class="trait-bar-head">
            <span><strong style="color:${tMeta.color}">● ${tMeta.name}</strong>${req ? `（目标 ≥${Math.round(req.minPotency)}）` : "（杂气）"}</span>
            <span><strong>${actual}</strong>${req ? (actual >= req.minPotency ? " ✅" : " ❌") : ""}</span>
          </div>
          <div class="trait-bar-track">
            <div class="trait-bar-fill" style="width:${pct}%;background:${tMeta.color}"></div>
          </div>
        </div>
      `;
    }).join("");

    const modeBadge = !res.best ? `<span class="tier-badge" style="background:#7a2e2e">无匹配丹方</span>`
      : res.isXuanbingColdShift ? `<span class="tier-badge" style="background:#1a6fc9">❄ 玄冰降变</span>`
      : res.mutatedPill ? `<span class="tier-badge" style="background:#7c2bd9">✨ 异变</span>`
      : res.best.matchMode === "EXACT" ? `<span class="tier-badge" style="background:#1d7f57">📜 古方 (+4)</span>`
      : `<span class="tier-badge" style="background:#b07a14">🧪 推演</span>`;

    const thermStatus = res.stepDistance === 0
      ? `<span class="pos">★ 契合 (+12)</span>`
      : res.stepDistance === 1
      ? `<span style="color:var(--gold);font-weight:700;">偏 1 档 (-15 · 封顶精成)</span>`
      : (res.isXuanbingColdShift
          ? `<span style="color:#1a6fc9;font-weight:700;">❄️ 过寒降变 (0损 · ×0.80)</span>`
          : `<span class="neg">⚠️ 偏 ${res.stepDistance} 档 (废丹损炉)</span>`);

    outEl.innerHTML = `
      <div class="panel-header">
        <h2>推演结果</h2>
        ${modeBadge}
      </div>

      <div class="sim-outcome-hero ${!res.flawed && displayPill ? "clickable" : ""}" ${!res.flawed && displayPill ? `data-sim-open="${esc(displayPill.pillId)}" title="点击查看「${esc(cleanPillName(displayPill.name))}」丹方详情"` : ""}>
        <div class="sim-outcome-icon">
          ${res.flawed || !displayPill ? charredIcon : renderIcon(displayPill, 46)}
        </div>
        <div style="flex:1;min-width:0;">
          <div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap;">
            <strong style="font-size:18px;">${res.flawed || !displayPill ? "焦糊废丹" : esc(cleanPillName(displayPill.name))}</strong>
            ${!res.flawed && displayPill ? renderTierBadge(displayPill.tier) : ""}
            ${!res.flawed && displayPill ? renderElementBadge(displayPill.element) : ""}
          </div>
          <div style="margin-top:4px;font-size:13px;">
            预期成色：<strong style="color:${res.qTier.color};font-size:15px;">${res.qTier.name}</strong>
            <span class="pill-sub">（纯度 ${res.purity} · 药效 ${res.qTier.mult.toFixed(2)}×${res.qTier.amp ? ` +${res.qTier.amp}级` : ""}）</span>
          </div>
          ${res.coldBoost > 1.01 ? `<div class="pos" style="font-size:12px;">❄️ 寒丹特化：药效 ×${res.coldBoost.toFixed(2)}</div>` : ""}
          ${res.coldBoost < 0.99 ? `<div style="color:#1a6fc9;font-weight:700;font-size:12px;">❄️ 寒滞折损：药效 ×${res.coldBoost.toFixed(2)}（不炸炉）</div>` : ""}
        </div>
      </div>

      ${res.warnings.map(w => `<div class="alert-box warn">⚠️ ${esc(w)}</div>`).join("")}

      <div class="stat-grid">
        <div class="stat-box">
          <div class="s-lbl">天劫 / 成率</div>
          <div class="s-val" style="font-size:13px;">
            <span style="color:${res.qTier.color}">${res.qTier.trib}</span> ·
            <span class="${res.condenseRate >= 0.999 ? "pos" : (res.condenseRate > 0 ? "" : "neg")}">
              ${res.flawed ? "0%（必废）" : (res.condenseRate >= 0.999 ? "100% 零损耗" : `${Math.round(res.condenseRate * 100)}% 成丹（余废）`)}
            </span>
          </div>
        </div>
        <div class="stat-box">
          <div class="s-lbl">耗时 / 产出 / 耐药</div>
          <div class="s-val" style="font-size:13px;">${res.best ? `${res.brewSec.toFixed(1)} 秒` : "—"} · ${1 + res.bonusYield} 颗${res.cauldron.batchBonusDivisor ? "（每4+1）" : ""}${!res.flawed && displayPill ? ` · ${displayPill.maxDoses > 0 ? `限服${displayPill.maxDoses}颗` : "无限服"}` : ""}</div>
        </div>
      </div>

      <div class="thermal-meter-wrap">
        <div style="display:flex;justify-content:space-between;font-size:12.5px;margin-bottom:5px;">
          <span>当前净寒热：<strong>${formatThermal(res.netThermal)}（${THERMAL_MAP.get(res.thermalState).name}）</strong></span>
          <span>${thermStatus}</span>
        </div>
        <div class="thermal-bar">
          ${DATA.thermalBands.map((b, i) => `<div class="thermal-seg ${b.id === res.preferredThermal ? "preferred" : ""}" style="width:${segWidths[i]}%;background:${b.color}" title="${b.name} (${b.min}~${b.max})"></div>`).join("")}
          <div class="thermal-needle" style="left:${needlePct}%"></div>
        </div>
        <div class="thermal-scale-labels">
          <span>-25 寒</span><span>-15 冷</span><span>0 温</span><span>+15 热</span><span>+25 炎</span>
        </div>
      </div>

      ${res.best ? `
        <div style="margin-top:12px;">
          <div class="slot-section-title">纯度拆解（上限 ${res.cauldron.maxPurity}）</div>
          <div class="breakdown-list">
            ${res.breakdown.map(b => `
              <div class="breakdown-row">
                <span>${esc(b.label)}</span>
                <span class="${b.val > 0 ? "pos" : (b.val < 0 ? "neg" : "")}">${b.val > 0 ? "+" + b.val : b.val}</span>
              </div>
            `).join("")}
          </div>
        </div>
      ` : ""}

      <div style="margin-top:12px;">
        <div class="slot-section-title">主料药性聚合</div>
        <div class="sub-card" style="padding:10px 12px;">
          ${traitBarsHtml || `<span class="pill-sub">无有效药性词条</span>`}
        </div>
      </div>

      ${!res.flawed && displayPill ? `
        <div style="margin-top:12px;">
          <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:5px;">
            <div class="slot-section-title" style="margin:0;">成丹效果（${state.effectMode === "xianxia" ? "修仙加成" : (DATA.meta?.vanillaEffectsEnabled === false ? "即时直效" : "原版药效")}）</div>
            <button class="th-eff-toggle" id="sim-eff-switch">${state.effectMode === "xianxia" ? (DATA.meta?.vanillaEffectsEnabled === false ? "切至直效" : "切回原版") : "✨ 看修仙"}</button>
          </div>
          <div class="sub-card" style="padding:10px 12px;font-size:13px;">
            ${state.effectMode === "xianxia"
              ? renderXianxiaSummaryHtml(displayPill.xianxia, res.qTier)
              : esc(summarizeEffects(displayPill.effects, res.qTier))}
          </div>
        </div>
      ` : ""}

      ${res.candidates.length > 1 ? `
        <div style="margin-top:12px;">
          <div class="slot-section-title">次选匹配（高阶 → 古方 → 门槛）</div>
          <div class="ing-list">
            ${res.candidates.slice(1, 6).map(c => `<span class="ing-chip" data-sim-open="${esc(c.recipe.pillId)}">${renderIcon(c.recipe, 16)} ${esc(cleanPillName(c.recipe.name))} (${c.recipe.tier}阶)</span>`).join("")}
          </div>
        </div>
      ` : ""}
    `;

    outEl.querySelectorAll("[data-sim-open]").forEach(el => {
      el.onclick = () => openRecipeModal(el.dataset.simOpen);
    });
    const simEffBtn = document.getElementById("sim-eff-switch");
    if (simEffBtn) simEffBtn.onclick = () => setEffectMode(state.effectMode === "xianxia" ? "vanilla" : "xianxia");
  }

  // ==================== TAB 4: MECHANICS PAGE ====================
  function renderMechanics() {
    const el = document.getElementById("mechanics-content");
    el.innerHTML = `
      <div class="panel-card">
        <div class="panel-header"><h2>🏺 四大 3×3×3 宝鼎对比</h2></div>
        <div class="mech-grid-2">
          ${DATA.cauldrons.map(c => `
            <div class="cauldron-card">
              <div style="display:flex;align-items:center;gap:12px;margin-bottom:8px;">
                ${c.icon ? `<img class="pixel-icon" src="${c.icon}" width="42" height="42" />` : "🏺"}
                <div>
                  <div style="font-size:16px;font-weight:800;">${esc(c.name)} <span class="flame-tag">${esc(c.role)}</span></div>
                  <div class="pill-sub">耐久 ${c.integrity} · 限 ${c.maxBatch} 颗 · ${esc(c.ceilingLabel)}</div>
                </div>
              </div>
              <div class="pill-sub" style="margin-bottom:6px;"><strong>引火/阵法：</strong>${esc(c.ignition)}</div>
              <ul>${c.features.map(f => `<li>${esc(f)}</li>`).join("")}</ul>
            </div>
          `).join("")}
        </div>
      </div>

      <div class="panel-card">
        <div class="panel-header"><h2>⚡ 十档成色与三档天劫（同丹同成色 64 堆叠）</h2></div>
        <div class="table-wrap" style="box-shadow:none;">
          <table class="wiki-table">
            <thead>
              <tr><th>成色档位</th><th>纯度区间</th><th>归档值</th><th>药效倍率</th><th>${DATA.meta?.vanillaEffectsEnabled === false ? "丹毒倍率" : "药水加成"}</th><th>对应天劫</th></tr>
            </thead>
            <tbody>
              ${DATA.qualityTiers.map(q => `
                <tr style="cursor:default;">
                  <td><strong style="color:${q.color}">${q.name}</strong></td>
                  <td>${q.min} ~ ${q.max}</td>
                  <td>${q.canonical}</td>
                  <td><strong>${q.mult.toFixed(2)}×</strong></td>
                  <td>${DATA.meta?.vanillaEffectsEnabled === false ? (danduMultiplierFor(q) === 0 ? "0.00×（无垢）" : `${danduMultiplierFor(q).toFixed(2)}×`) : (q.amp > 0 ? `+${q.amp} 级` : "—")}</td>
                  <td>${esc(q.trib)}</td>
                </tr>
              `).join("")}
            </tbody>
          </table>
        </div>
      </div>

      <div class="panel-card">
        <div class="panel-header"><h2>🌡 五档温性与核心铁律</h2></div>
        <div class="stat-grid" style="grid-template-columns:repeat(auto-fit,minmax(190px,1fr));margin-bottom:12px;">
          ${DATA.thermalBands.map(b => `
            <div class="stat-box" style="border-color:${b.color}55;background:${b.bg}55;">
              <div class="s-lbl" style="color:${b.color};font-weight:700;">${b.name} · ${b.desc || ""}</div>
              <div class="s-val">${b.min} ~ ${b.max > 0 ? "+" + b.max : b.max}</div>
            </div>
          `).join("")}
        </div>
        <div class="sub-card" style="font-size:13px;line-height:1.7;">
          <strong>1. 纯灵草入炉：</strong>仅接纳 <strong>42 株七阶灵草</strong>；禁同材叠槽，分阶需 ≥ <strong>2 / 3 / 4 / 5 味</strong>不同主料，自由推演每味主料品阶须 <strong>≥ 丹阶 - 1</strong>。<br/>
          <strong>2. 难度税与加成：</strong>1~7 阶炼制难度 <strong>0 / -3 / -6 / -10 / -14 / -18 / -22</strong>；对应丹牌 <strong>+3 / +4 / +5 / +6 / +8 / +10 / +12</strong>；九霄 1~4 针 <strong>+6 / +12 / +18 / +24</strong>（七阶百草+仙牌+满4针可登顶 120 三纹极境）。<br/>
          <strong>3. 凝丹成率：</strong>上成（≥70）<strong>100% 零损耗</strong>；中成（50~69）按丹阶 <strong>90% / 80% / 70%</strong>，粗成（26~49）<strong>55%</strong>（失败化废丹）；玄冰鼎中成以上 <strong>100%</strong>、粗成 <strong>78%</strong>。<br/>
          <strong>4. 寒热与过载：</strong>契合 <strong>+12</strong>；偏 1 档 <strong>-15 且封顶精成</strong>；偏 ≥2 档<strong>必废丹损炉</strong>（玄冰过寒 0 损炉降变 ×0.80）；总药力 > <strong>4.0×</strong> 过载反噬。<br/>
          <strong>5. 耐药上限与洗髓补差：</strong>回血/战辅/清毒丹<strong>无限服用</strong>；筑体/悟性/灵力上限限服 <strong>5→2 颗</strong>、修为 <strong>8 颗</strong>、破境核心 <strong>2 颗</strong>、灵根 <strong>3 颗</strong>、延寿/仙丹 <strong>3/2/1 颗</strong>；服满后高成色可替换最低记录补差。已停用原版药水 Buff，仅留瞬回、清毒与修仙联动。<br/>
          <strong>6. 交互与视觉：</strong>四大宝鼎各有独立碰撞箱（开窗可穿透、封炉闭合晶窗）；悬炉丹牌按<strong>主药→辅料</strong>两阶段装填，防同草混槽；背包格内按 1~7 阶显示静态光晕，手持与掉落保持纯净丹体（废丹保留原贴图）。
        </div>
      </div>

      <div class="panel-card">
        <div class="panel-header"><h2>☯ 五行共鸣（+3）与千分制灵根</h2></div>
        <div class="stat-grid" style="grid-template-columns:repeat(auto-fit,minmax(165px,1fr));margin-bottom:12px;">
          ${(DATA.elements || []).map(e => `
            <div class="stat-box" style="border-color:${e.color}55;background:${e.bg}66;">
              <div class="s-lbl" style="color:${e.color};font-weight:700;">${e.icon} ${e.name}行</div>
              <div class="s-val" style="font-size:13px;">${esc(e.desc)}</div>
            </div>
          `).join("")}
        </div>
        <div class="sub-card" style="font-size:13px;line-height:1.75;">
          <strong>1. 五行相生奖励：</strong>主导五行与丹药同系或满足<strong>木→火→土→金→水→木</strong>（或含混元材），成丹 <strong>+3 纯度</strong>，零相克惩罚。<br/>
          <strong>2. 千分制归一化：</strong>灵根总分恒定 <strong>1000</strong>，单系 <strong>&lt;100（10%）</strong> 视为杂质不计入有效灵根；五系均在 <strong>180~220</strong> 为隐藏<strong>五行混元道根</strong>。<br/>
          <strong>3. 灵根丹盲推与洗练：</strong>25 味（1~5 阶）灵根丹只需本命五行领衔且<strong>（本命+相生母+混元）≥ 75%</strong> 即可推演；每阶限服 3 颗，加权后按 <code>round((E+Δ)/(1000+Δ)×1000)</code> 归一化（中成 +20/+35/+65/+110/+180，随成色 0.75×~4.20× 放大）。
        </div>
      </div>

      <div class="panel-card">
        <div class="panel-header"><h2>🌿 十四药性与七阶药力</h2></div>
        <div class="sub-card" style="margin-bottom:12px;font-size:13px;">
          <strong>七阶药力：</strong>
          ${DATA.tiers.map(t => `<span style="margin-right:10px;">${renderTierBadge(t.level)} <strong>${t.potency}</strong></span>`).join("")}
          <div class="pill-sub" style="margin-top:6px;">成熟度：残 <strong>0.6×</strong> · 成 <strong>1.0×</strong> · 百 <strong>1.5×</strong>；主药性 <strong>100%</strong> · 辅药性 <strong>50%</strong>。</div>
        </div>
        <div class="traits-grid">
          ${DATA.traits.map(t => `
            <div class="trait-info-card">
              <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:4px;">
                ${renderTraitTag(t.id)}
                <span class="pill-sub">${esc(t.group)}</span>
              </div>
              <div class="pill-sub">${esc(t.desc)}</div>
            </div>
          `).join("")}
        </div>
      </div>

      <div class="panel-card">
        <div class="panel-header"><h2>✨ 环境催化</h2></div>
        <div class="mech-grid-2" style="grid-template-columns:repeat(auto-fit,minmax(260px,1fr));margin-bottom:0;">
          <div class="sub-card">
            <strong>🌑 废丹肥田异变</strong>
            <p class="pill-sub" style="margin:6px 0 0;">焦糊废丹可点化灵草催熟或触发异变，亦可用于堆肥。</p>
          </div>
          <div class="sub-card">
            <strong>⚡ 天劫淬炼雷纹藤</strong>
            <p class="pill-sub" style="margin:6px 0 0;">高阶天劫波及灵植或铜块/避雷针环境，可衍生雷纹藤。</p>
          </div>
          <div class="sub-card">
            <strong>☯ 双火衍九叶灵芝</strong>
            <p class="pill-sub" style="margin:6px 0 0;">双火宝鼎周边灵草享最高 5× 催熟，有几率衍生九叶灵芝。</p>
          </div>
        </div>
      </div>
    `;
  }

  // ==================== INIT & EVENT BINDING ====================
  function init() {
    applyTheme(state.theme);

    document.getElementById("badge-recipes").textContent = DATA.recipes.length;
    document.getElementById("badge-herbs").textContent = DATA.herbs.length;
    document.getElementById("footer-stats").textContent =
      `共 ${DATA.recipes.length} 味丹方 · ${DATA.meta.spiritHerbCount} 株灵草 · ${DATA.meta.generatedDate}`;

    // Nav tabs
    document.querySelectorAll(".nav-tab").forEach(btn => {
      btn.onclick = () => switchTab(btn.dataset.tab);
    });
    document.getElementById("btn-theme").onclick = () => applyTheme(state.theme === "dark" ? "light" : "dark");

    // Recipe controls
    const rSearch = document.getElementById("recipe-search");
    rSearch.oninput = () => { state.rSearch = rSearch.value; renderRecipes(); };
    document.getElementById("recipe-search-clear").onclick = () => { rSearch.value = ""; state.rSearch = ""; renderRecipes(); };
    document.getElementById("recipe-sort").onchange = (e) => { state.rSort = e.target.value; renderRecipes(); };
    const vanillaBtn = document.getElementById("eff-vanilla-btn");
    if (vanillaBtn && DATA.meta?.vanillaEffectsEnabled === false) {
      vanillaBtn.textContent = "即时直效";
    }
    vanillaBtn.onclick = () => setEffectMode("vanilla");
    document.getElementById("eff-xianxia-btn").onclick = () => setEffectMode("xianxia");
    vanillaBtn.classList.toggle("active", state.effectMode === "vanilla");
    document.getElementById("eff-xianxia-btn").classList.toggle("active", state.effectMode === "xianxia");
    document.getElementById("view-table-btn").onclick = () => {
      state.rView = "table";
      document.getElementById("view-table-btn").classList.add("active");
      document.getElementById("view-cards-btn").classList.remove("active");
      renderRecipes();
    };
    document.getElementById("view-cards-btn").onclick = () => {
      state.rView = "cards";
      document.getElementById("view-cards-btn").classList.add("active");
      document.getElementById("view-table-btn").classList.remove("active");
      renderRecipes();
    };
    document.getElementById("recipe-reset-all").onclick = () => {
      state.rSearch = ""; rSearch.value = "";
      state.rCategory = "all"; state.rTier = 0; state.rElement = "all"; state.rRootFilter = "all"; state.rThermal = "all"; state.rFlame = "all"; state.rTrait = "all";
      buildFilterChips(); renderRecipes();
    };

    // Herb controls
    const hSearch = document.getElementById("herb-search");
    hSearch.oninput = () => { state.hSearch = hSearch.value; renderHerbs(); };
    document.getElementById("herb-search-clear").onclick = () => { hSearch.value = ""; state.hSearch = ""; renderHerbs(); };
    document.getElementById("herb-sort").onchange = (e) => { state.hSort = e.target.value; renderHerbs(); };
    document.getElementById("herb-reset-all").onclick = () => {
      state.hSearch = ""; hSearch.value = "";
      state.hCat = "all"; state.hTier = 0; state.hElement = "all"; state.hThermal = "all"; state.hEco = "all"; state.hTrait = "all";
      buildFilterChips(); renderHerbs();
    };

    // Simulator controls
    document.querySelectorAll("#sim-flame-picker .seg-btn").forEach(btn => {
      btn.onclick = () => { state.sim.flame = btn.dataset.flame; renderSimulator(); };
    });
    document.querySelectorAll("#sim-cold-tier-picker .seg-btn").forEach(btn => {
      btn.onclick = () => { state.sim.coldTier = Number(btn.dataset.cold); renderSimulator(); };
    });
    document.getElementById("sim-plaque").onchange = (e) => { state.sim.plaqueTier = Number(e.target.value); renderSimulatorOutput(); };
    document.getElementById("sim-spires").oninput = (e) => {
      state.sim.spires = Number(e.target.value);
      document.getElementById("sim-spires-val").textContent = state.sim.spires;
      renderSimulatorOutput();
    };
    document.getElementById("sim-clear").onclick = () => {
      state.sim.mains = [null, null, null, null, null];
      state.sim.aux = [null, null];
      renderSimulator();
    };
    document.getElementById("sim-all-mature").onclick = () => {
      state.sim.mains.forEach(s => { if (s) s.maturityIdx = 0; });
      renderSimulator();
    };
    document.getElementById("sim-all-century").onclick = () => {
      state.sim.mains.forEach(s => { if (s) s.maturityIdx = 1; });
      renderSimulator();
    };
    document.getElementById("sim-demo-mutation").onclick = () => {
      state.sim.cauldron = "JIUXIAO_THUNDER";
      state.sim.spires = 4;
      loadRecipeIntoSimulator("aewcys_alchemy:violet_heaven_pill");
      state.sim.mains.forEach(s => { if (s) s.maturityIdx = 1; });
      renderSimulator();
    };
    document.getElementById("sim-mat-search").oninput = (e) => { state.sim.pickerSearch = e.target.value; renderSimulatorPicker(); };
    document.querySelectorAll("#sim-mat-mode .seg-btn").forEach(btn => {
      btn.onclick = () => { state.sim.pickerTarget = btn.dataset.target; renderSimulatorPicker(); };
    });

    // Modal close
    document.getElementById("modal-close-btn").onclick = closeModal;
    document.getElementById("detail-modal").addEventListener("click", (e) => {
      if (e.target.id === "detail-modal") closeModal();
    });
    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape") closeModal();
    });

    buildFilterChips();
    renderRecipes();
    renderHerbs();
    renderMechanics();
  }

  init();
})();
