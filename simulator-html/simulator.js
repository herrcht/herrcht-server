// Espelho fiel de GameProperties.EconomyConfig.defaultBuildings() e BuildingCatalog
const DEFAULT_BUILDINGS = {
    ADMINISTRATIVE_CENTER: {
        label: "Centro Administrativo",
        baseResourceCosts: { CONSTRUCTION_MATERIALS: 120, MINERALS: 40 },
        baseCreditCost: 100,
        baseBuildSeconds: 30,
        costMultiplier: 1.50,
        timeMultiplier: 1.40,
        baseEnergyProduction: 0,
        baseEnergyConsumption: 5,
        baseProductionPerHour: {},
        baseConsumptionPerHour: {},
        baseStorageBonus: 1000,
        baseHousingBonus: 0,
        baseJobSlots: 50,
        creditPerWorkerPerHour: 0.15
    },
    HOUSING: {
        label: "Complexo Habitacional",
        baseResourceCosts: { CONSTRUCTION_MATERIALS: 60, MINERALS: 10 },
        baseCreditCost: 40,
        baseBuildSeconds: 20,
        costMultiplier: 1.42,
        timeMultiplier: 1.32,
        baseEnergyProduction: 0,
        baseEnergyConsumption: 4,
        baseProductionPerHour: {},
        baseConsumptionPerHour: {},
        baseStorageBonus: 0,
        baseHousingBonus: 250,
        baseJobSlots: 0,
        creditPerWorkerPerHour: 0
    },
    POWER_PLANT: {
        label: "Usina de Energia",
        baseResourceCosts: { CONSTRUCTION_MATERIALS: 70, MINERALS: 30 },
        baseCreditCost: 50,
        baseBuildSeconds: 25,
        costMultiplier: 1.45,
        timeMultiplier: 1.35,
        baseEnergyProduction: 40,
        baseEnergyConsumption: 0,
        baseProductionPerHour: {},
        baseConsumptionPerHour: {},
        baseStorageBonus: 0,
        baseHousingBonus: 0,
        baseJobSlots: 0,
        creditPerWorkerPerHour: 0
    },
    WATER_TREATMENT_PLANT: {
        label: "Estação de Tratamento de Água",
        baseResourceCosts: { CONSTRUCTION_MATERIALS: 65, MINERALS: 20 },
        baseCreditCost: 45,
        baseBuildSeconds: 25,
        costMultiplier: 1.45,
        timeMultiplier: 1.35,
        baseEnergyProduction: 0,
        baseEnergyConsumption: 6,
        baseProductionPerHour: { WATER: 60 },
        baseConsumptionPerHour: {},
        baseStorageBonus: 0,
        baseHousingBonus: 0,
        baseJobSlots: 0,
        creditPerWorkerPerHour: 0
    },
    HYDROPONIC_FARM: {
        label: "Fazenda Hidropônica",
        baseResourceCosts: { CONSTRUCTION_MATERIALS: 75, MINERALS: 15 },
        baseCreditCost: 50,
        baseBuildSeconds: 25,
        costMultiplier: 1.45,
        timeMultiplier: 1.35,
        baseEnergyProduction: 0,
        baseEnergyConsumption: 6,
        baseProductionPerHour: { FOOD: 60 },
        baseConsumptionPerHour: { WATER: 15 },
        baseStorageBonus: 0,
        baseHousingBonus: 0,
        baseJobSlots: 0,
        creditPerWorkerPerHour: 0
    },
    MINING_COMPLEX: {
        label: "Complexo de Mineração",
        baseResourceCosts: { CONSTRUCTION_MATERIALS: 80, MINERALS: 25 },
        baseCreditCost: 60,
        baseBuildSeconds: 30,
        costMultiplier: 1.45,
        timeMultiplier: 1.35,
        baseEnergyProduction: 0,
        baseEnergyConsumption: 8,
        baseProductionPerHour: { MINERALS: 55 },
        baseConsumptionPerHour: {},
        baseStorageBonus: 0,
        baseHousingBonus: 0,
        baseJobSlots: 0,
        creditPerWorkerPerHour: 0
    },
    MATERIAL_FACTORY: {
        label: "Fábrica de Materiais",
        baseResourceCosts: { CONSTRUCTION_MATERIALS: 90, MINERALS: 35 },
        baseCreditCost: 70,
        baseBuildSeconds: 30,
        costMultiplier: 1.45,
        timeMultiplier: 1.35,
        baseEnergyProduction: 0,
        baseEnergyConsumption: 10,
        baseProductionPerHour: { CONSTRUCTION_MATERIALS: 45 },
        baseConsumptionPerHour: { MINERALS: 20 },
        baseStorageBonus: 0,
        baseHousingBonus: 0,
        baseJobSlots: 0,
        creditPerWorkerPerHour: 0
    },
    WAREHOUSE: {
        label: "Armazém Planetário",
        baseResourceCosts: { CONSTRUCTION_MATERIALS: 85, MINERALS: 20 },
        baseCreditCost: 50,
        baseBuildSeconds: 25,
        costMultiplier: 1.48,
        timeMultiplier: 1.30,
        baseEnergyProduction: 0,
        baseEnergyConsumption: 2,
        baseProductionPerHour: {},
        baseConsumptionPerHour: {},
        baseStorageBonus: 1500,
        baseHousingBonus: 0,
        baseJobSlots: 0,
        creditPerWorkerPerHour: 0
    },
    MARKET: {
        label: "Mercado Colonial",
        baseResourceCosts: { CONSTRUCTION_MATERIALS: 100, MINERALS: 20 },
        baseCreditCost: 120,
        baseBuildSeconds: 35,
        costMultiplier: 1.48,
        timeMultiplier: 1.35,
        baseEnergyProduction: 0,
        baseEnergyConsumption: 6,
        baseProductionPerHour: {},
        baseConsumptionPerHour: { FOOD: 8, WATER: 8 },
        baseStorageBonus: 0,
        baseHousingBonus: 0,
        baseJobSlots: 120,
        creditPerWorkerPerHour: 0.25
    },
    INDUSTRY: {
        label: "Indústria Pesada",
        baseResourceCosts: { CONSTRUCTION_MATERIALS: 140, MINERALS: 60 },
        baseCreditCost: 150,
        baseBuildSeconds: 45,
        costMultiplier: 1.50,
        timeMultiplier: 1.38,
        baseEnergyProduction: 0,
        baseEnergyConsumption: 14,
        baseProductionPerHour: {},
        baseConsumptionPerHour: { MINERALS: 15 },
        baseStorageBonus: 0,
        baseHousingBonus: 0,
        baseJobSlots: 200,
        creditPerWorkerPerHour: 0.45
    }
};

const STARTER_BUILDINGS = new Set([
    "ADMINISTRATIVE_CENTER",
    "HOUSING",
    "POWER_PLANT",
    "WATER_TREATMENT_PLANT",
    "HYDROPONIC_FARM",
    "MINING_COMPLEX",
    "MATERIAL_FACTORY"
]);

const RESOURCE_KEYS = ["FOOD", "WATER", "CONSTRUCTION_MATERIALS", "MINERALS"];
const RESOURCE_LABELS = {
    FOOD: "Comida",
    WATER: "Água",
    CONSTRUCTION_MATERIALS: "Mat. Const.",
    MINERALS: "Minerais"
};

let buildingLevels = {};

function resetBuildingLevels() {
    buildingLevels = {};
    for (const key of Object.keys(DEFAULT_BUILDINGS)) {
        buildingLevels[key] = STARTER_BUILDINGS.has(key) ? 1 : 0;
    }
}

// ============================================================================
// FUNÇÕES MATEMÁTICAS IDÊNTICAS AO BACKEND (BuildingCatalog & PlanetEconomyService)
// ============================================================================

function scaleLinearExp(base, level, levelGrowthBase) {
    if (level <= 0 || base === 0) return 0;
    const factor = level * Math.pow(levelGrowthBase, level - 1);
    return round4(base * factor);
}

function scaleEnergy(base, level, levelGrowthBase) {
    if (level <= 0 || base === 0) return 0;
    return Math.round(base * level * Math.pow(levelGrowthBase, level - 1));
}

function round4(val) {
    return Math.round(val * 10000) / 10000;
}

function round2(val) {
    return Math.round(val * 100) / 100;
}

function getRules() {
    return {
        levelGrowthBase: parseFloat(document.getElementById("rule-level-growth").value) || 1.12,
        adminCenterSpeedBonusPerLevel: parseFloat(document.getElementById("rule-admin-speed").value) || 0.08,
        minBuildDurationSeconds: 3,
        foodPerCapitaPerHour: parseFloat(document.getElementById("rule-food-pc").value) || 0,
        waterPerCapitaPerHour: parseFloat(document.getElementById("rule-water-pc").value) || 0,
        basePopGrowthPerHour: parseFloat(document.getElementById("rule-pop-growth").value) || 0,
        popStarvationDecayPerHour: parseFloat(document.getElementById("rule-pop-decay").value) || 0,
        minStorageCapacity: parseFloat(document.getElementById("rule-min-storage").value) || 500,
        minPopulation: 10.0,
        minEnergyEfficiency: parseFloat(document.getElementById("rule-min-energy").value) || 0.25
    };
}

function calculateEnergyBalance(levels, rules) {
    let prod = 0;
    let cons = 0;
    for (const [key, spec] of Object.entries(DEFAULT_BUILDINGS)) {
        const level = levels[key] || 0;
        if (level <= 0) continue;
        prod += scaleEnergy(spec.baseEnergyProduction, level, rules.levelGrowthBase);
        cons += scaleEnergy(spec.baseEnergyConsumption, level, rules.levelGrowthBase);
    }
    const net = prod - cons;
    let efficiency = 1.0;
    if (net < 0 && cons > 0) {
        efficiency = Math.max(rules.minEnergyEfficiency, prod / cons);
    }
    return { production: prod, consumption: cons, net, efficiency };
}

function calculateWorkforce(population, morale, corruption, levels, rules) {
    let housing = 0;
    let totalSlots = 0;
    let weightedRateSum = 0;

    for (const [key, spec] of Object.entries(DEFAULT_BUILDINGS)) {
        const level = levels[key] || 0;
        if (level <= 0) continue;
        housing += scaleLinearExp(spec.baseHousingBonus, level, rules.levelGrowthBase);
        const slots = scaleLinearExp(spec.baseJobSlots, level, rules.levelGrowthBase);
        if (slots > 0) {
            totalSlots += slots;
            weightedRateSum += slots * spec.creditPerWorkerPerHour;
        }
    }

    const employed = Math.min(population, totalSlots);
    const employmentRate = population > 0 ? employed / population : 1.0;
    const avgCreditPerWorker = totalSlots > 0 ? weightedRateSum / totalSlots : 0;
    const grossCreditsPerHour = round4(employed * avgCreditPerWorker);
    const moraleFactor = morale / 100.0;
    const corruptionFactor = Math.max(0, 1.0 - corruption);
    const netCreditsPerHour = round4(grossCreditsPerHour * moraleFactor * corruptionFactor);

    return {
        housingCapacity: round4(housing),
        totalJobSlots: round4(totalSlots),
        employedPopulation: round4(employed),
        employmentRate,
        grossCreditsPerHour,
        netCreditsPerHour
    };
}

function recalculateRates(population, levels, rules) {
    let totalStorage = 0;
    const totalProd = { FOOD: 0, WATER: 0, CONSTRUCTION_MATERIALS: 0, MINERALS: 0 };
    const totalCons = { FOOD: 0, WATER: 0, CONSTRUCTION_MATERIALS: 0, MINERALS: 0 };

    for (const [key, spec] of Object.entries(DEFAULT_BUILDINGS)) {
        const level = levels[key] || 0;
        if (level <= 0) continue;
        totalStorage += scaleLinearExp(spec.baseStorageBonus, level, rules.levelGrowthBase);

        for (const [res, base] of Object.entries(spec.baseProductionPerHour)) {
            totalProd[res] += scaleLinearExp(base, level, rules.levelGrowthBase);
        }
        for (const [res, base] of Object.entries(spec.baseConsumptionPerHour)) {
            totalCons[res] += scaleLinearExp(base, level, rules.levelGrowthBase);
        }
    }

    totalCons.FOOD += population * rules.foodPerCapitaPerHour;
    totalCons.WATER += population * rules.waterPerCapitaPerHour;

    const storageCapacity = round4(Math.max(totalStorage, rules.minStorageCapacity));
    for (const res of RESOURCE_KEYS) {
        totalProd[res] = round4(totalProd[res]);
        totalCons[res] = round4(totalCons[res]);
    }

    return { productionPerHour: totalProd, consumptionPerHour: totalCons, storageCapacity };
}

function runSimulation() {
    const rules = getRules();
    const totalHours = Math.max(1, parseFloat(document.getElementById("sim-hours").value) || 48);
    const stepMinutes = Math.max(1, parseFloat(document.getElementById("sim-step-minutes").value) || 15);
    const acceleration = parseFloat(document.getElementById("sim-acceleration").value) || 1.0;
    const corruption = parseFloat(document.getElementById("sim-corruption").value) || 0.0;

    let population = parseFloat(document.getElementById("init-pop").value) || 100;
    let credits = parseFloat(document.getElementById("init-credits").value) || 0;
    let morale = 75.0;

    const amounts = {
        FOOD: parseFloat(document.getElementById("init-food").value) || 0,
        WATER: parseFloat(document.getElementById("init-water").value) || 0,
        CONSTRUCTION_MATERIALS: parseFloat(document.getElementById("init-materials").value) || 0,
        MINERALS: parseFloat(document.getElementById("init-minerals").value) || 0
    };

    const energy = calculateEnergyBalance(buildingLevels, rules);
    let rates = recalculateRates(population, buildingLevels, rules);
    let wfInitial = calculateWorkforce(population, morale, corruption, buildingLevels, rules);

    const series = [{
        hour: 0,
        population,
        housingCapacity: wfInitial.housingCapacity,
        morale,
        credits,
        storageCapacity: rates.storageCapacity,
        amounts: { ...amounts }
    }];

    const stepHoursBase = stepMinutes / 60.0;
    const steps = Math.ceil(totalHours / stepHoursBase);
    let depletionInfo = {};

    for (let i = 1; i <= steps; i++) {
        const realHoursElapsed = Math.min(stepHoursBase, totalHours - (i - 1) * stepHoursBase);
        const currentHour = round4((i - 1) * stepHoursBase + realHoursElapsed);
        const effectiveHours = realHoursElapsed * acceleration;

        // 1. Atualiza estoques de recursos
        for (const res of RESOURCE_KEYS) {
            const effProd = rates.productionPerHour[res] * energy.efficiency;
            const netPerHour = effProd - rates.consumptionPerHour[res];
            const delta = netPerHour * effectiveHours;
            let updated = amounts[res] + delta;

            if (updated < 0) {
                updated = 0;
            } else if (updated > rates.storageCapacity && amounts[res] <= rates.storageCapacity) {
                updated = rates.storageCapacity;
            }
            if (amounts[res] > 0 && updated === 0 && depletionInfo[res] === undefined) {
                depletionInfo[res] = currentHour;
            }
            amounts[res] = round4(updated);
        }

        // 2. Créditos antes da atualização demográfica (mesma ordem do PlanetEconomyService.materializeUntil)
        const wfBefore = calculateWorkforce(population, morale, corruption, buildingLevels, rules);
        const creditsEarned = round4(wfBefore.netCreditsPerHour * effectiveHours);
        if (creditsEarned > 0) {
            credits = round4(credits + creditsEarned);
        }

        // 3. População e Moral
        const hasFood = amounts.FOOD > 0;
        const hasWater = amounts.WATER > 0;
        const housingCap = wfBefore.housingCapacity;

        if (hasFood && hasWater && population < housingCap) {
            const moraleMultiplier = morale / 75.0;
            const growth = population * rules.basePopGrowthPerHour * moraleMultiplier * effectiveHours;
            population = Math.min(housingCap, population + growth);
        } else if (!hasFood || !hasWater) {
            const loss = population * rules.popStarvationDecayPerHour * effectiveHours;
            population = Math.max(rules.minPopulation, population - loss);
        }
        population = round4(population);

        let nextMorale = 70.0;
        nextMorale += energy.net >= 0 ? 10.0 : -25.0;
        nextMorale += hasFood ? 5.0 : -30.0;
        nextMorale += hasWater ? 5.0 : -30.0;
        nextMorale += (wfBefore.employmentRate - 0.5) * 20.0;
        morale = round2(Math.max(0.0, Math.min(100.0, nextMorale)));

        // 4. Recalcula taxas de consumo demográfico
        rates = recalculateRates(population, buildingLevels, rules);

        series.push({
            hour: currentHour,
            population,
            housingCapacity: wfBefore.housingCapacity,
            morale,
            credits,
            storageCapacity: rates.storageCapacity,
            amounts: { ...amounts }
        });
    }

    const finalPoint = series[series.length - 1];
    const wfFinal = calculateWorkforce(finalPoint.population, finalPoint.morale, corruption, buildingLevels, rules);

    renderKpis(series, energy, wfInitial, wfFinal, rates, depletionInfo, rules);
    renderCharts(series);
    renderUpgradeTable(corruption, acceleration, rules);
}

// ============================================================================
// RENDERIZAÇÃO DE UI E GRÁFICOS CANVAS
// ============================================================================

function renderBuildingsList() {
    const container = document.getElementById("buildings-list");
    container.innerHTML = "";
    for (const [key, spec] of Object.entries(DEFAULT_BUILDINGS)) {
        const row = document.createElement("div");
        row.className = "building-row";
        row.innerHTML = `
            <div>
                <div class="b-name">${spec.label}</div>
                <div class="b-meta"><code>${key}</code></div>
            </div>
            <input type="number" min="0" max="50" value="${buildingLevels[key]}" data-building="${key}" />
        `;
        row.querySelector("input").addEventListener("input", (e) => {
            buildingLevels[key] = Math.max(0, parseInt(e.target.value, 10) || 0);
            runSimulation();
        });
        container.appendChild(row);
    }
}

function renderKpis(series, energy, wfInitial, wfFinal, finalRates, depletionInfo, rules) {
    const first = series[0];
    const last = series[series.length - 1];
    const popDeltaPct = ((last.population - first.population) / first.population) * 100;

    // Crescimento teórico em 6h e 24h com moral nominal (75)
    const growth6hPct = (Math.pow(1 + rules.basePopGrowthPerHour, 6) - 1) * 100;
    const growth24hPct = (Math.pow(1 + rules.basePopGrowthPerHour, 24) - 1) * 100;

    const foodNet = round2(finalRates.productionPerHour.FOOD * energy.efficiency - finalRates.consumptionPerHour.FOOD);
    const waterNet = round2(finalRates.productionPerHour.WATER * energy.efficiency - finalRates.consumptionPerHour.WATER);

    const kpis = [
        {
            label: `População Final (${last.hour}h)`,
            value: last.population.toFixed(1),
            sub: `${popDeltaPct >= 0 ? "+" : ""}${popDeltaPct.toFixed(1)}% | Teto: ${last.housingCapacity.toFixed(0)}`,
            cls: popDeltaPct >= 0 ? "kpi-ok" : "kpi-bad"
        },
        {
            label: "Taxa Cresc. Nominal (Moral 75)",
            value: `+${growth6hPct.toFixed(2)}% / 6h`,
            sub: `+${growth24hPct.toFixed(2)}% / dia (${(rules.basePopGrowthPerHour * 100).toFixed(2)}%/h)`,
            cls: "kpi-ok"
        },
        {
            label: "Balanço Energético",
            value: `${energy.net >= 0 ? "+" : ""}${energy.net} MW`,
            sub: `${energy.production}/${energy.consumption} | Eficiência ${(energy.efficiency * 100).toFixed(0)}%`,
            cls: energy.net >= 0 ? "kpi-ok" : "kpi-warn"
        },
        {
            label: "Balanço Comida / Água (Final)",
            value: `${foodNet >= 0 ? "+" : ""}${foodNet} / ${waterNet >= 0 ? "+" : ""}${waterNet} /h`,
            sub: depletionInfo.FOOD || depletionInfo.WATER
                ? `Escassez em: ${depletionInfo.FOOD ? `Comida ${depletionInfo.FOOD}h ` : ""}${depletionInfo.WATER ? `Água ${depletionInfo.WATER}h` : ""}`
                : "Sem escassez no período",
            cls: (foodNet >= 0 && waterNet >= 0) ? "kpi-ok" : "kpi-bad"
        },
        {
            label: "Créditos Finais",
            value: last.credits.toFixed(0),
            sub: `Renda: +${wfFinal.netCreditsPerHour.toFixed(2)}/h (Emprego ${(wfFinal.employmentRate * 100).toFixed(0)}%)`,
            cls: "kpi-ok"
        },
        {
            label: "Moral Final",
            value: `${last.morale.toFixed(1)}%`,
            sub: `Inicial: ${first.morale.toFixed(1)}% | Armazém: ${last.storageCapacity.toFixed(0)}`,
            cls: last.morale >= 70 ? "kpi-ok" : (last.morale >= 45 ? "kpi-warn" : "kpi-bad")
        }
    ];

    const grid = document.getElementById("kpi-grid");
    grid.innerHTML = kpis.map(k => `
        <div class="kpi-card">
            <div class="kpi-label">${k.label}</div>
            <div class="kpi-value ${k.cls}">${k.value}</div>
            <div class="kpi-sub">${k.sub}</div>
        </div>
    `).join("");
}

function drawLineChart(canvasId, series, lines, maxOverride = null) {
    const canvas = document.getElementById(canvasId);
    const ctx = canvas.getContext("2d");
    const w = canvas.width;
    const h = canvas.height;
    ctx.clearRect(0, 0, w, h);

    const pad = { top: 20, right: 20, bottom: 28, left: 58 };
    const plotW = w - pad.left - pad.right;
    const plotH = h - pad.top - pad.bottom;

    let maxVal = maxOverride ?? 1;
    if (maxOverride === null) {
        for (const p of series) {
            for (const line of lines) {
                const v = line.accessor(p);
                if (v > maxVal) maxVal = v;
            }
        }
        maxVal *= 1.1;
    }

    // Grid horizontal
    ctx.strokeStyle = "#1e293b";
    ctx.fillStyle = "#94a3b8";
    ctx.font = "11px sans-serif";
    ctx.textAlign = "right";
    const gridRows = 5;
    for (let i = 0; i <= gridRows; i++) {
        const y = pad.top + (plotH * i) / gridRows;
        const val = maxVal * (1 - i / gridRows);
        ctx.beginPath();
        ctx.moveTo(pad.left, y);
        ctx.lineTo(w - pad.right, y);
        ctx.stroke();
        ctx.fillText(val >= 1000 ? `${(val / 1000).toFixed(1)}k` : val.toFixed(0), pad.left - 8, y + 4);
    }

    // Eixo X (tempo em horas)
    ctx.textAlign = "center";
    const maxHour = series[series.length - 1].hour || 1;
    const xTicks = 6;
    for (let i = 0; i <= xTicks; i++) {
        const x = pad.left + (plotW * i) / xTicks;
        const hr = (maxHour * i) / xTicks;
        ctx.fillText(`${hr.toFixed(0)}h`, x, h - 8);
    }

    // Curvas
    for (const line of lines) {
        ctx.strokeStyle = line.color;
        ctx.lineWidth = line.width || 2;
        ctx.setLineDash(line.dash || []);
        ctx.beginPath();
        series.forEach((p, idx) => {
            const x = pad.left + (p.hour / maxHour) * plotW;
            const y = pad.top + plotH - (line.accessor(p) / maxVal) * plotH;
            if (idx === 0) ctx.moveTo(x, y);
            else ctx.lineTo(x, y);
        });
        ctx.stroke();
    }
    ctx.setLineDash([]);
}

function renderCharts(series) {
    // Escala moral para caber visualmente junto com população
    const maxPopOrCap = Math.max(100, ...series.map(p => Math.max(p.population, p.housingCapacity))) * 1.1;

    drawLineChart("chart-population", series, [
        { color: "#94a3b8", dash: [5, 5], width: 1.5, accessor: p => p.housingCapacity },
        { color: "#f59e0b", width: 1.5, accessor: p => (p.morale / 100) * maxPopOrCap },
        { color: "#38bdf8", width: 2.5, accessor: p => p.population }
    ], maxPopOrCap);

    drawLineChart("chart-resources", series, [
        { color: "#64748b", dash: [5, 5], width: 1.5, accessor: p => p.storageCapacity },
        { color: "#4ade80", width: 2, accessor: p => p.amounts.FOOD },
        { color: "#22d3ee", width: 2, accessor: p => p.amounts.WATER },
        { color: "#fb923c", width: 2, accessor: p => p.amounts.CONSTRUCTION_MATERIALS },
        { color: "#c084fc", width: 2, accessor: p => p.amounts.MINERALS }
    ]);

    drawLineChart("chart-credits", series, [
        { color: "#facc15", width: 2.5, accessor: p => p.credits }
    ]);
}

function renderUpgradeTable(corruption, acceleration, rules) {
    const tbody = document.querySelector("#upgrade-table tbody");
    const adminLevel = buildingLevels.ADMINISTRATIVE_CENTER || 1;
    const adminSpeedBonus = 1.0 + rules.adminCenterSpeedBonusPerLevel * Math.max(0, adminLevel);
    const corruptionFactor = 1.0 + corruption;

    tbody.innerHTML = Object.entries(DEFAULT_BUILDINGS).map(([key, spec]) => {
        const level = buildingLevels[key] || 0;
        const levelFactor = Math.pow(spec.costMultiplier, level);

        const costs = Object.entries(spec.baseResourceCosts)
            .map(([res, base]) => `${RESOURCE_LABELS[res]}: ${Math.ceil(base * levelFactor * corruptionFactor)}`)
            .join(", ") || "—";

        const creditCost = Math.ceil(spec.baseCreditCost * levelFactor * corruptionFactor);
        const rawSec = spec.baseBuildSeconds * Math.pow(spec.timeMultiplier, level);
        const durationSec = Math.max(rules.minBuildDurationSeconds, Math.ceil(((rawSec / adminSpeedBonus) * corruptionFactor) / acceleration));

        const prodParts = Object.entries(spec.baseProductionPerHour)
            .map(([res, base]) => `+${scaleLinearExp(base, level, rules.levelGrowthBase).toFixed(1)} ${RESOURCE_LABELS[res]}/h`);
        const consParts = Object.entries(spec.baseConsumptionPerHour)
            .map(([res, base]) => `-${scaleLinearExp(base, level, rules.levelGrowthBase).toFixed(1)} ${RESOURCE_LABELS[res]}/h`);
        if (spec.baseEnergyProduction > 0) prodParts.push(`+${scaleEnergy(spec.baseEnergyProduction, level, rules.levelGrowthBase)} MW`);
        if (spec.baseEnergyConsumption > 0) consParts.push(`-${scaleEnergy(spec.baseEnergyConsumption, level, rules.levelGrowthBase)} MW`);
        if (spec.baseHousingBonus > 0) prodParts.push(`+${scaleLinearExp(spec.baseHousingBonus, level, rules.levelGrowthBase).toFixed(0)} Hab.`);
        if (spec.baseStorageBonus > 0) prodParts.push(`+${scaleLinearExp(spec.baseStorageBonus, level, rules.levelGrowthBase).toFixed(0)} Armaz.`);
        if (spec.baseJobSlots > 0) prodParts.push(`${scaleLinearExp(spec.baseJobSlots, level, rules.levelGrowthBase).toFixed(0)} Vagas`);

        return `
            <tr>
                <td><strong>${spec.label}</strong></td>
                <td>Nv. ${level} &rarr; ${level + 1}</td>
                <td>${[...prodParts, ...consParts].join(" | ") || "—"}</td>
                <td>${costs}</td>
                <td>${creditCost}</td>
                <td>${durationSec}s</td>
            </tr>
        `;
    }).join("");
}

function generateYamlSnippet() {
    const r = getRules();
    return `herrcht:
  game:
    acceleration: ${document.getElementById("sim-acceleration").value}
    starter:
      credits: ${document.getElementById("init-credits").value}
      food: ${document.getElementById("init-food").value}
      water: ${document.getElementById("init-water").value}
      construction-materials: ${document.getElementById("init-materials").value}
      minerals: ${document.getElementById("init-minerals").value}
      population: ${document.getElementById("init-pop").value}
    economy:
      rules:
        level-growth-base: ${r.levelGrowthBase}
        admin-center-speed-bonus-per-level: ${r.adminCenterSpeedBonusPerLevel}
        min-build-duration-seconds: ${r.minBuildDurationSeconds}
        food-per-capita-per-hour: ${r.foodPerCapitaPerHour}
        water-per-capita-per-hour: ${r.waterPerCapitaPerHour}
        base-pop-growth-per-hour: ${r.basePopGrowthPerHour}
        pop-starvation-decay-per-hour: ${r.popStarvationDecayPerHour}
        min-storage-capacity: ${r.minStorageCapacity}
        min-population: ${r.minPopulation}
        min-energy-efficiency: ${r.minEnergyEfficiency}`;
}

// ============================================================================
// EVENTOS E INICIALIZAÇÃO
// ============================================================================

document.querySelectorAll("input, select").forEach(el => {
    el.addEventListener("input", runSimulation);
});

document.getElementById("btn-preset-v02").addEventListener("click", () => {
    document.getElementById("rule-pop-growth").value = "0.0021";
    document.getElementById("rule-pop-decay").value = "0.0050";
    runSimulation();
});

document.getElementById("btn-preset-v03").addEventListener("click", () => {
    document.getElementById("rule-pop-growth").value = "0.0082";
    document.getElementById("rule-pop-decay").value = "0.0195";
    runSimulation();
});

document.getElementById("btn-reset-buildings").addEventListener("click", () => {
    resetBuildingLevels();
    renderBuildingsList();
    runSimulation();
});

document.getElementById("btn-export-yaml").addEventListener("click", () => {
    document.getElementById("yaml-output").textContent = generateYamlSnippet();
    document.getElementById("yaml-modal").classList.remove("hidden");
});

document.getElementById("btn-close-modal").addEventListener("click", () => {
    document.getElementById("yaml-modal").classList.add("hidden");
});

document.getElementById("btn-copy-yaml").addEventListener("click", () => {
    navigator.clipboard.writeText(document.getElementById("yaml-output").textContent);
    const btn = document.getElementById("btn-copy-yaml");
    btn.textContent = "Copiado!";
    setTimeout(() => (btn.textContent = "Copiar YAML"), 1500);
});

resetBuildingLevels();
renderBuildingsList();
runSimulation();