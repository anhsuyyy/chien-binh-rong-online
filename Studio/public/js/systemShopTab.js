import { APP, escapeHtml, showSyncToast, apiPost, getDefaultItemInfo } from './state.js';

const basePriceCache = new Map();

const CAT_LABELS = {
  mounts: '🛸 Thú cưỡi / Ván bay',
  costumes: '🎭 Cải trang',
  accessories: '💍 Phụ kiện',
  shopItems: '🛒 Shop NPC & Khác',
};

function mapServerCatKey(rawCat) {
  if (rawCat === 'mount' || rawCat === 'mounts') return 'mounts';
  if (rawCat === 'costume' || rawCat === 'costumes') return 'costumes';
  if (rawCat === 'accessory' || rawCat === 'accessories') return 'accessories';
  return 'shopItems';
}

function summarizeOptions(itemId, optNameMap) {
  const opts = getDefaultItemInfo(itemId)?.options || [];
  if (!opts.length) return '';
  return opts.slice(0, 4).map(o => {
    const nm = optNameMap.get(Number(o.optId ?? o.id)) || `Opt #${o.optId}`;
    return nm.replace('#', String(o.param));
  }).join(' · ');
}

function buildCatalogRows() {
  const cat = APP.DATA?.studioMeta?.shopCatalog;
  const itemById = new Map((APP.DATA?.items || []).map(x => [x.id, x]));
  const rawOpts = Array.isArray(APP.DATA?.itemOptions)
    ? APP.DATA.itemOptions
    : Object.entries(APP.DATA?.itemOptions || {}).map(([id, name]) => ({ id: Number(id), name }));
  const optNameMap = new Map(rawOpts.map(o => [Number(o.id), String(o.name || '').replace(/\[#[0-9a-fA-F]{6}\]/g, '').trim()]));

  const rows = [];
  const seen = new Set();

  const ovPrices = APP.DATA?.overrides?.shopPriceOverrides || {};
  const pushRawEntry = (raw, catKey) => {
    const id = Number(raw.id ?? raw.templateId ?? 0);
    if (!(id > 0) || seen.has(id)) return;
    seen.add(id);
    const tpl = itemById.get(id);
    const ovEntry = ovPrices[String(id)];
    const rawOvGold = ovEntry?.gold ?? ovEntry?.goldPrice;
    const rawOvGem = ovEntry?.gem ?? ovEntry?.gemPrice;
    const hasOv = (rawOvGold !== undefined && rawOvGold !== null && Number(rawOvGold) >= 0)
      || (rawOvGem !== undefined && rawOvGem !== null && Number(rawOvGem) >= 0);

    const hasExplicitBase = raw.baseGold !== undefined || raw.baseGem !== undefined;
    let baseGold = hasExplicitBase
      ? (raw.baseGold ?? -1)
      : (raw.currency === 'gold' ? (raw.price ?? -1) : (raw.currency === 'gem' ? -1 : (raw.gold ?? raw.goldPrice ?? -1)));
    let baseGem = hasExplicitBase
      ? (raw.baseGem ?? -1)
      : (raw.currency === 'gem' ? (raw.price ?? -1) : (raw.currency === 'gold' ? -1 : (raw.gem ?? raw.gemPrice ?? -1)));
    baseGold = Number.isFinite(Number(baseGold)) ? Number(baseGold) : -1;
    baseGem = Number.isFinite(Number(baseGem)) ? Number(baseGem) : -1;

    let basePriceOverridden = false;
    if (!hasOv && (baseGold >= 0 || baseGem >= 0)) {
      basePriceCache.set(id, { baseGold, baseGem });
    } else if (hasOv && !hasExplicitBase) {
      const cached = basePriceCache.get(id);
      if (cached) {
        baseGold = cached.baseGold;
        baseGem = cached.baseGem;
      } else {
        basePriceOverridden = true;
      }
    }

    const optSum = summarizeOptions(id, optNameMap);
    const extraNote = raw.summary || raw.desc || raw.note || (catKey === 'mounts' ? 'Nền 55/55' : '');
    const summary = [extraNote, optSum].filter(Boolean).join(' · ');
    rows.push({
      id,
      catKey,
      subCat: raw.category || '',
      name: raw.name || tpl?.name || `Item #${id}`,
      iconId: raw.iconId || tpl?.iconId || 102,
      baseGold,
      baseGem,
      basePriceOverridden,
      summary,
    });
  };

  if (Array.isArray(cat)) {
    for (const raw of cat) pushRawEntry(raw, mapServerCatKey(raw.category));
  } else if (cat && typeof cat === 'object') {
    for (const catKey of ['mounts', 'costumes', 'accessories', 'shopItems']) {
      for (const raw of (Array.isArray(cat[catKey]) ? cat[catKey] : [])) pushRawEntry(raw, catKey);
    }
  }

  for (const idKey of Object.keys(ovPrices)) {
    const id = Number(idKey);
    if (!id || seen.has(id)) continue;
    const tpl = itemById.get(id);
    rows.push({
      id, catKey: 'shopItems', subCat: 'override',
      name: tpl?.name || `Item #${id}`, iconId: tpl?.iconId || 102,
      baseGold: -1, baseGem: -1, summary: summarizeOptions(id, optNameMap) || 'Override thủ công',
    });
  }
  return rows;
}

function formatBasePrice(baseGold, baseGem) {
  const parts = [];
  if (baseGold >= 0) parts.push(`${baseGold.toLocaleString()} Vàng`);
  if (baseGem >= 0) parts.push(`${baseGem.toLocaleString()} Ngọc`);
  return parts.length ? parts.join(' / ') : '—';
}

export function renderSystemShopTab() {
  const flagsBox = document.getElementById('sysFeatureFlagsGrid');
  const flags = APP.DATA?.studioMeta?.featureFlags || {};
  const flagEntries = Object.entries(flags);
  if (!flagEntries.length) {
    flagsBox.innerHTML = '<div class="meta" style="color:#fde68a;">⚠️ Server Java :7551 chưa bật hoặc offline — không đọc được FeatureFlags &amp; shopCatalog trực tiếp.</div>';
  } else {
    flagsBox.innerHTML = flagEntries.map(([name, val]) => {
      const isOn = val === true || (typeof val === 'number' && val > 0);
      const pillTxt = typeof val === 'boolean' ? (val ? 'BẬT (true)' : 'TẮT (false)') : String(val);
      return `
        <div class="flag-card">
          <code style="color:#e2e8f0;font-size:11.5px;">${escapeHtml(name)}</code>
          <span class="flag-pill ${isOn ? 'on' : 'off'}">${escapeHtml(pillTxt)}</span>
        </div>`;
    }).join('');
  }

  const catFlt = document.getElementById('selSysShopCat').value;
  const q = document.getElementById('inpSysShopSearch').value.trim().toLowerCase();
  const ovMap = APP.DATA?.overrides?.shopPriceOverrides || {};
  const rows = buildCatalogRows().filter(r => {
    if (catFlt !== 'all' && r.catKey !== catFlt) return false;
    if (q && !r.name.toLowerCase().includes(q) && String(r.id) !== q) return false;
    return true;
  });

  const tbody = document.getElementById('sysShopTableBody');
  if (!rows.length) {
    tbody.innerHTML = '<tr><td colspan="7" class="meta">Chưa có dữ liệu shopCatalog từ Server :7551 (hoặc không khớp bộ lọc).</td></tr>';
    return;
  }

  tbody.innerHTML = rows.map(r => {
    const ov = ovMap[String(r.id)] || {};
    const rawGold = ov.gold ?? ov.goldPrice;
    const rawGem = ov.gem ?? ov.gemPrice;
    const ovGold = rawGold !== undefined && rawGold !== null && Number(rawGold) >= 0 ? Number(rawGold) : '';
    const ovGem = rawGem !== undefined && rawGem !== null && Number(rawGem) >= 0 ? Number(rawGem) : '';
    const locked = getDefaultItemInfo(r.id)?.tradeLocked;
    const hasOv = ovGold !== '' || ovGem !== '';
    const baseCell = r.basePriceOverridden
      ? `${formatBasePrice(r.baseGold, r.baseGem)}<div class="meta">(giá đang bán · đang override)</div>`
      : formatBasePrice(r.baseGold, r.baseGem);
    return `
      <tr data-shopid="${r.id}">
        <td><b>#${r.id}</b></td>
        <td style="text-align:left;">
          <div class="flex-row" style="flex-wrap:nowrap;">
            <img src="/res/icon/${r.iconId}.png" style="width:28px;height:28px;object-fit:contain;" />
            <div>
              <div style="font-weight:700;">${escapeHtml(r.name)} ${locked ? '<span class="tag locked">🔒</span>' : ''} ${hasOv ? '<span class="tag override">✏️</span>' : ''}</div>
              ${r.summary ? `<div class="meta">${escapeHtml(r.summary)}</div>` : ''}
            </div>
          </div>
        </td>
        <td><span class="tag edit">${CAT_LABELS[r.catKey] || r.catKey}</span></td>
        <td>${baseCell}</td>
        <td><input type="number" class="sys-ov-gold" min="-1" placeholder="-1 (gốc)" value="${ovGold}" style="width:110px;" /></td>
        <td><input type="number" class="sys-ov-gem" min="-1" placeholder="-1 (gốc)" value="${ovGem}" style="width:95px;" /></td>
        <td><button type="button" class="warn-btn mini-btn sys-shop-reset">↺ Gốc</button></td>
      </tr>`;
  }).join('');

  tbody.querySelectorAll('tr[data-shopid]').forEach(tr => {
    const inpGold = tr.querySelector('.sys-ov-gold');
    const inpGem = tr.querySelector('.sys-ov-gem');
    inpGold.oninput = () => {
      const v = inpGold.value.trim();
      if (v !== '' && Number(v) >= 0) inpGem.value = '';
    };
    inpGem.oninput = () => {
      const v = inpGem.value.trim();
      if (v !== '' && Number(v) >= 0) inpGold.value = '';
    };
  });

  tbody.querySelectorAll('.sys-shop-reset').forEach(btn => {
    btn.onclick = async () => {
      const id = btn.closest('tr').dataset.shopid;
      const res = await apiPost('/api/overrides/reset-entry', { section: 'shop', id });
      if (!res.ok) return;
      APP.DATA.overrides = res.overrides;
      if (!res.serverReload || res.serverReload.ok !== false) {
        try {
          const metaR = await fetch('/api/studio-meta');
          if (metaR.ok) {
            const metaData = await metaR.json();
            if (metaData && metaData.ok) APP.DATA.studioMeta = metaData;
          }
        } catch {}
      }
      renderSystemShopTab();
      showSyncToast(res, `↺ Đã khôi phục giá gốc Shop cho vật phẩm #${id}!`);
    };
  });
}

export function initSystemShopTab() {
  document.getElementById('selSysShopCat').onchange = renderSystemShopTab;
  document.getElementById('inpSysShopSearch').oninput = renderSystemShopTab;
  document.getElementById('btnSaveSysShop').onclick = async () => {
    const nextOverrides = { ...(APP.DATA?.overrides?.shopPriceOverrides || {}) };
    document.querySelectorAll('#sysShopTableBody tr[data-shopid]').forEach(tr => {
      const id = tr.dataset.shopid;
      const gRaw = tr.querySelector('.sys-ov-gold').value.trim();
      const mRaw = tr.querySelector('.sys-ov-gem').value.trim();
      let gold = gRaw === '' ? -1 : Math.round(Number(gRaw));
      let gem = mRaw === '' ? -1 : Math.round(Number(mRaw));
      if (!Number.isFinite(gold) || gold < 0) gold = -1;
      if (!Number.isFinite(gem) || gem < 0) gem = -1;
      if (gold >= 0 && gem >= 0) gem = -1;
      if (gold >= 0 || gem >= 0) {
        nextOverrides[id] = { gold, gem };
      } else {
        delete nextOverrides[id];
      }
    });
    const res = await apiPost('/api/shop/save-overrides', { shopPriceOverrides: nextOverrides });
    if (!res.ok) return;
    APP.DATA.overrides = res.overrides;
    renderSystemShopTab();
    showSyncToast(res, `💾 Đã lưu ${Object.keys(res.overrides?.shopPriceOverrides || {}).length} giá Shop Override & đồng bộ nóng!`);
  };
}
