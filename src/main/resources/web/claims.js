// FriendsSMP: Chunk-Claims auf der BlueMap-Karte anzeigen und per Klick claimen/freigeben.
// Wird von BlueMap geladen, nachdem die Karte fertig ist (Eintrag in settings.json "scripts").
(() => {
  "use strict";
  const app = window.bluemap;
  const BM = window.BlueMap;
  if (!app || !BM || !app.mapViewer) {
    console.warn("[FriendsSMP] BlueMap nicht gefunden, Claims deaktiviert.");
    return;
  }

  const SET_ID = "fsmp-claims";
  const SELECT_SET_ID = "fsmp-selection";
  const COLORS = {
    mine: { r: 76, g: 175, b: 80 },
    trusted: { r: 255, g: 193, b: 7 },
    other: { r: 229, g: 57, b: 53 },
    select: { r: 66, g: 165, b: 245 },
  };
  const Y = 64;

  let me = null;          // { name, claims, limit, maps }
  let claims = new Map(); // "x,z" -> { x, z, owner, mine, trusted }
  let claimMode = false;

  // ------------------------------------------------------------ Marker-Sets

  // BlueMap ersetzt bei jedem markers.json-Update alle fremden Marker-Sets.
  // Unsere Sets in die Ausnahmeliste aufnehmen, damit sie bleiben.
  const root = app.mapViewer.markers;
  if (typeof root.updateMarkerSetsFromData === "function") {
    const orig = root.updateMarkerSetsFromData.bind(root);
    root.updateMarkerSetsFromData = (data, ignore = []) => orig(data, [...ignore, SET_ID, SELECT_SET_ID]);
  }

  const claimSet = new BM.MarkerSet(SET_ID);
  claimSet.data.label = "Claims";
  claimSet.data.toggleable = true;
  root.add(claimSet);

  const selectSet = new BM.MarkerSet(SELECT_SET_ID);
  selectSet.data.toggleable = false; // nicht im Marker-Menue (listed ist nur lesbar)
  root.add(selectSet);

  const esc = (s) => String(s).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

  function chunkShape(cx, cz, color, fillAlpha, label) {
    const x0 = cx * 16, z0 = cz * 16;
    return {
      type: "shape",
      label: label,
      position: { x: x0 + 8, y: Y, z: z0 + 8 },
      shape: [{ x: x0, z: z0 }, { x: x0 + 16, z: z0 }, { x: x0 + 16, z: z0 + 16 }, { x: x0, z: z0 + 16 }],
      shapeY: Y,
      depthTest: false,
      lineWidth: 2,
      lineColor: { ...color, a: 1 },
      fillColor: { ...color, a: fillAlpha },
    };
  }

  // Im Claim-Modus sollen Klicks auf vorhandene Marker zur Karte durchgehen.
  function passClicksThrough(set) {
    set.markers.forEach((m) => {
      if (m.__fsmp) return;
      const original = m.onClick ? m.onClick.bind(m) : () => false;
      m.onClick = (evt) => (claimMode ? false : original(evt));
      m.__fsmp = true;
    });
  }

  function drawClaims() {
    const data = {};
    for (const c of claims.values()) {
      const color = c.mine ? COLORS.mine : c.trusted ? COLORS.trusted : COLORS.other;
      const label = c.mine ? "Dein Claim" : esc(c.owner) + (c.trusted ? " (du darfst bauen)" : "");
      data[`c_${c.x}_${c.z}`] = chunkShape(c.x, c.z, color, 0.25, label);
    }
    claimSet.updateMarkersFromData(data);
    passClicksThrough(claimSet);
  }

  function showSelection(cx, cz) {
    const sel = cx === null ? null : { ...chunkShape(cx, cz, COLORS.select, 0.35, "Auswahl"), listed: false };
    selectSet.updateMarkersFromData(sel ? { sel } : {});
    passClicksThrough(selectSet);
  }

  // ------------------------------------------------------------ Server

  const currentMap = () => app.mapViewer.map?.data?.id ?? null;
  const claimable = () => !!(me && me.maps && currentMap() in me.maps);

  async function api(path, options = {}) {
    const res = await fetch("fsmp/api/" + path, { credentials: "same-origin", ...options });
    if (res.status === 401) {
      location.reload(); // Sitzung abgelaufen -> Anmeldeseite
      throw new Error("Nicht angemeldet");
    }
    return res.json();
  }

  async function loadMe() {
    me = await api("me");
    updatePanel();
  }

  async function loadClaims() {
    const mapId = currentMap();
    if (!mapId) return;
    const list = await api("claims?map=" + encodeURIComponent(mapId));
    claims = new Map(list.map((c) => [`${c.x},${c.z}`, c]));
    drawClaims();
  }

  async function act(endpoint, cx, cz) {
    const result = await api(endpoint, {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-FSMP": "1" },
      body: JSON.stringify({ map: currentMap(), x: cx, z: cz }),
    });
    toast(result.message, result.ok);
    await Promise.all([loadMe(), loadClaims()]);
  }

  // ------------------------------------------------------------ Oberflaeche

  const panel = document.createElement("div");
  panel.className = "fsmp-panel";
  panel.innerHTML = `
    <div class="fsmp-title">Claims</div>
    <div class="fsmp-info"></div>
    <button type="button" class="fsmp-toggle"></button>
    <div class="fsmp-hint"></div>
    <a class="fsmp-logout" href="logout">Abmelden</a>`;
  document.body.appendChild(panel);
  const infoEl = panel.querySelector(".fsmp-info");
  const toggleEl = panel.querySelector(".fsmp-toggle");
  const hintEl = panel.querySelector(".fsmp-hint");

  toggleEl.addEventListener("click", () => {
    claimMode = !claimMode;
    closeDialog();
    updatePanel();
  });

  function updatePanel() {
    if (!me) return;
    infoEl.innerHTML = `${esc(me.name)}<br>Geclaimt: <b>${me.claims}/${me.limit}</b>`;
    const ok = claimable();
    toggleEl.disabled = !ok;
    toggleEl.textContent = claimMode && ok ? "Claim-Modus beenden" : "Chunks claimen";
    toggleEl.classList.toggle("fsmp-active", claimMode && ok);
    hintEl.textContent = !ok
      ? "Auf dieser Karte kann nicht geclaimt werden."
      : claimMode
        ? "Klicke auf einen Chunk zum Claimen oder auf einen eigenen zum Freigeben."
        : "";
  }

  const dialog = document.createElement("div");
  dialog.className = "fsmp-dialog";
  dialog.hidden = true;
  document.body.appendChild(dialog);

  function closeDialog() {
    dialog.hidden = true;
    showSelection(null);
  }

  function openDialog(cx, cz) {
    const c = claims.get(`${cx},${cz}`);
    let text, action = null, label = "";
    if (!c) {
      text = `Chunk ${cx}, ${cz} ist frei.`;
      action = "claim";
      label = "Claimen";
    } else if (c.mine) {
      text = `Chunk ${cx}, ${cz} gehört dir.`;
      action = "unclaim";
      label = "Freigeben";
    } else {
      text = `Chunk ${cx}, ${cz} gehört ${esc(c.owner)}.`;
    }
    dialog.innerHTML = `<div>${text}</div><div class="fsmp-buttons">
      ${action ? `<button type="button" class="fsmp-ok">${label}</button>` : ""}
      <button type="button" class="fsmp-cancel">${action ? "Abbrechen" : "OK"}</button></div>`;
    dialog.hidden = false;
    showSelection(cx, cz);
    dialog.querySelector(".fsmp-cancel").onclick = closeDialog;
    const okBtn = dialog.querySelector(".fsmp-ok");
    if (okBtn) {
      okBtn.onclick = async () => {
        okBtn.disabled = true;
        try {
          await act(action, cx, cz);
        } finally {
          closeDialog();
        }
      };
    }
  }

  let toastTimer = null;
  const toastEl = document.createElement("div");
  toastEl.className = "fsmp-toast";
  toastEl.hidden = true;
  document.body.appendChild(toastEl);

  function toast(message, ok) {
    toastEl.textContent = message;
    toastEl.classList.toggle("fsmp-error", !ok);
    toastEl.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => (toastEl.hidden = true), 4000);
  }

  // ------------------------------------------------------------ Ereignisse

  app.events.addEventListener("bluemapMapInteraction", (e) => {
    if (!claimMode || !claimable()) return;
    const d = e.detail || {};
    if (d.data && d.data.doubleTap) return; // Doppelklick = Zoom
    const hit = d.hiresHit || (d.lowresHits || []).find(Boolean) || d.hit;
    if (!hit) return;
    const p = hit.pointOnLine || hit.point;
    openDialog(Math.floor(p.x) >> 4, Math.floor(p.z) >> 4);
  });

  app.events.addEventListener("bluemapMapChanged", () => {
    closeDialog();
    claims = new Map();
    drawClaims();
    updatePanel();
    loadClaims().catch(console.error);
  });

  // Andere Spieler claimen auch: regelmaessig aktualisieren.
  setInterval(() => loadClaims().catch(() => {}), 15000);

  loadMe().then(loadClaims).catch(console.error);
})();
