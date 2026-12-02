const $ = s => document.querySelector(s);
const nb = n => Number(n).toLocaleString('fr-FR');
const ETATS = { PENSE: 'Pense', AFFAME: 'Affamé', MANGE: 'Mange' };
const TYPES = { HUNGRY: ['AFFAME', 'A faim'], EATING: ['MANGE', 'Mange'], DONE: ['PENSE', 'A fini'] };

async function api(port, chemin, methode = 'GET') {
  try {
    const r = await fetch(`/api/relais/${port}${chemin}`, { method: methode });
    return r.ok ? await r.json() : null;
  } catch { return null; }
}

function plafond(max) {
  if (max <= 0) return 1;
  const p = 10 ** Math.floor(Math.log10(max));
  return [1, 2, 2.5, 5, 10].map(m => m * p).find(v => v >= max);
}

function grilleY(l, h, m, max, unite) {
  let s = '';
  for (let i = 0; i <= 4; i++) {
    const v = max * i / 4, y = m.h + (h - m.h - m.b) * (1 - i / 4);
    s += `<line class="${i ? 'grille-ligne' : 'axe'}" x1="${m.g}" x2="${l - m.d}" y1="${y}" y2="${y}"/>`;
    s += `<text x="${m.g - 8}" y="${y + 4}" text-anchor="end">${nb(Math.round(v * 10) / 10)}${unite}</text>`;
  }
  return s;
}

function barres(el, items, { unite = '' } = {}) {
  if (!items.length) { el.innerHTML = '<div class="vide">Aucune donnée</div>'; return; }
  const l = el.clientWidth || 500, h = 220, m = { h: 20, b: 26, g: 48, d: 8 };
  const max = plafond(Math.max(...items.map(i => i.valeur)));
  const bande = (l - m.g - m.d) / items.length, bl = Math.min(56, bande * 0.6), base = h - m.b;
  let s = grilleY(l, h, m, max, unite);
  items.forEach((it, i) => {
    const x = m.g + bande * i + (bande - bl) / 2, y = base - (base - m.h) * it.valeur / max;
    const r = Math.min(4, (base - y) / 2);
    s += `<path fill="var(--serie-1)" data-tip="${it.tip ?? it.label + ' : ' + nb(it.valeur) + unite}"
      d="M${x},${base} V${y + r} Q${x},${y} ${x + r},${y} H${x + bl - r} Q${x + bl},${y} ${x + bl},${y + r} V${base} Z"/>`;
    s += `<text class="valeur-barre" x="${x + bl / 2}" y="${y - 6}" text-anchor="middle">${nb(it.valeur)}</text>`;
    s += `<text x="${x + bl / 2}" y="${h - 8}" text-anchor="middle">${it.label}</text>`;
  });
  el.innerHTML = `<svg height="${h}">${s}</svg>`;
}

document.addEventListener('mousemove', e => {
  const cible = e.target.closest?.('[data-tip]'), b = $('#infobulle');
  if (!cible) { b.style.display = 'none'; return; }
  b.textContent = cible.dataset.tip;
  b.style.display = 'block';
  b.style.left = (e.clientX + 14) + 'px';
  b.style.top = (e.clientY + 14) + 'px';
});

const kpi = (id, libelle, l = 'l3') =>
  `<div class="carte kpi ${l}" id="${id}"><div class="libelle">${libelle}</div><div class="valeur">–</div></div>`;

function majKpi(id, valeur, classe = '') {
  const c = document.getElementById(id);
  if (!c) return;
  c.classList.remove('alerte', 'bon');
  if (classe) c.classList.add(classe);
  c.querySelector('.valeur').textContent = valeur;
}

const pastille = (classe, texte) => `<span class="pastille ${classe}">${texte}</span>`;
const carte = (l, titre, corps) => `<div class="carte ${l}"><h2>${titre}</h2>${corps}</div>`;

function statut(classe, texte) {
  $('#statut').innerHTML = texte ? pastille(classe, texte) : '';
}

function tuilesPhilosophes(philos) {
  if (!philos.length) return '<div class="vide">Aucun événement reçu</div>';
  return philos.map(p => `<div class="tuile ${p.etat}">
      <div class="nom">${p.id}</div>
      <div style="margin-top:8px">${pastille(p.etat, ETATS[p.etat])}</div>
      <div class="detail">${nb(p.repas)} repas · horloge ${nb(p.lamport)}</div>
    </div>`).join('');
}

function tuilesFourchettes(fourchettes) {
  return fourchettes.map((f, i) => `<div class="tuile ${f.prise ? 'prise' : 'libre'}">
      <div class="nom">F${i}</div><div class="detail">${f.texte}</div></div>`).join('');
}

function tableEvenements(evts) {
  if (!evts.length) return '<div class="vide">Aucun événement</div>';
  return `<table><tr><th>Lamport</th><th>Philosophe</th><th>Événement</th><th>Fourchettes</th></tr>${
    [...evts].reverse().map(e => `<tr><td>${nb(e.lamport)}</td><td>${e.philosophe}</td>
      <td>${pastille(TYPES[e.type][0], TYPES[e.type][1])}</td>
      <td>${(e.fourchettes || []).map(f => 'F' + f).join(', ')}</td></tr>`).join('')}</table>`;
}

const FAILLES = {
  interblocage: 'les 5 tiennent leur fourchette gauche et attendent la droite',
  courseCritique: 'deux demandes simultanées obtiennent la même fourchette',
  reponsePerimee: '« disponible » puis « prendre » : la réponse a changé entre les deux',
  liberationParUnAutre: "un philosophe libère la fourchette d'un autre",
  accaparement: 'un philosophe prend toutes les fourchettes',
  perteDEtatAuRedemarrage: 'un redémarrage du superviseur oublie qui tient quoi',
};

function pagePhilosophes(cfg) {
  return {
    structure() {
      const supp = cfg.type === 'verrou' ? kpi('k-accords', 'Accords', 'l2') + kpi('k-refus', 'Refus', 'l2') : '';
      const l = supp ? 'l2' : 'l3';
      return `<div class="grille">
        ${kpi('k-repas', 'Repas', l)}${kpi('k-max', 'Mangeurs simultanés (max)', l)}
        ${kpi('k-viol', 'Violations', l)}${kpi('k-horloge', 'Horloge de Lamport (max)', l)}${supp}
        ${carte('l12', 'Philosophes', '<div class="tuiles" id="philos"></div>')}
        ${cfg.type !== 'gates' ? carte('l12', 'Fourchettes', '<div class="tuiles" id="fourch"></div>') : ''}
        ${cfg.type === 'jetons' ? carte('l12', 'État local de chaque philosophe', '<div id="noeuds"></div>') : ''}
        ${carte('l12', 'Repas par philosophe', '<div id="g-repas"></div>')}
        ${carte('l6', 'Violations de l\'exclusion mutuelle', '<div class="defile"><ul class="liste" id="violations"></ul></div>')}
        ${carte('l6', 'Derniers événements (ordre de Lamport)', '<div class="defile" id="evts"></div>')}
        ${cfg.type === 'naif' ? carte('l12', 'Failles détectées par les tests (FaillesSuperviseurNaifTest)', '<ul class="liste" id="failles"></ul>') : ''}
      </div>`;
    },
    async init() {
      if (cfg.type === 'naif') {
        const cas = (await (await fetch('/api/tests')).json()).cas.filter(c => c.classe === 'FaillesSuperviseurNaifTest');
        $('#failles').innerHTML = cas.length
          ? Object.entries(FAILLES).map(([nom, texte]) => {
              const c = cas.find(x => x.nom.replace('()', '') === nom);
              return `<li>${c?.reussi ? pastille('ko', 'Faille démontrée') : pastille('neutre', 'Non testée')} <b>${nom}</b> : ${texte}</li>`;
            }).join('')
          : '<li class="vide">Lancez les tests : .\\mvnw.cmd install</li>';
      }
    },
    async maj() {
      const [m, sup, noeuds] = await Promise.all([
        api(cfg.moniteur, '/api/etat'),
        cfg.superviseur ? api(cfg.superviseur, cfg.type === 'naif' ? '/api/fourchettes' : '/api/etat') : null,
        cfg.type === 'jetons' ? Promise.all(cfg.philosophes.map(p => api(p, '/api/etat'))) : null,
      ]);
      if (!m) { horsLigne(); return; }
      const philos = m.philosophes;
      const repas = philos.reduce((s, p) => s + p.repas, 0);
      majKpi('k-repas', nb(repas));
      majKpi('k-max', m.maxMangeursSimultanes);
      majKpi('k-viol', nb(m.violations.length), m.violations.length ? 'alerte' : 'bon');
      majKpi('k-horloge', nb(Math.max(0, ...philos.map(p => p.lamport))));
      $('#philos').innerHTML = tuilesPhilosophes(philos);

      let fourchettes = null;
      if (cfg.type === 'naif' && sup) {
        fourchettes = sup.map(d => ({ prise: d !== 'libre', texte: d === 'libre' ? 'libre' : 'prise par ' + d }));
      } else if (cfg.type === 'verrou' && sup) {
        fourchettes = sup.fourchettes.map(d => ({ prise: d !== null, texte: d === null ? 'libre' : 'prise par P' + d }));
        majKpi('k-accords', nb(sup.accords));
        majKpi('k-refus', nb(sup.refus));
      } else if (cfg.type === 'jetons' && noeuds) {
        fourchettes = cfg.philosophes.map((_, f) => {
          const n = noeuds.find(x => x && x.jetons.includes(f));
          if (!n) return { prise: false, texte: 'jeton en transit' };
          const utilise = n.etat === 'MANGE' && n.maDemande?.fourchettes.includes(f);
          return { prise: utilise, texte: `jeton chez P${n.id}${utilise ? ' · utilisée' : ''}` };
        });
        $('#noeuds').innerHTML = `<table><tr><th>Philosophe</th><th>État</th><th>Horloge</th><th>Jetons</th><th>Sa demande</th><th>Demandes connues (par priorité)</th></tr>${
          noeuds.map((n, i) => n ? `<tr><td>P${n.id}</td><td>${pastille(n.etat, ETATS[n.etat])}</td><td>${nb(n.horloge)}</td>
            <td>${n.jetons.map(j => 'T' + j).join(', ') || '–'}</td>
            <td>${n.maDemande ? `ts ${n.maDemande.ts} · F${n.maDemande.fourchettes.join(', F')}` : '–'}</td>
            <td>${n.file.map(d => `P${d.de} (ts ${d.ts})`).join(' · ') || '–'}</td></tr>`
            : `<tr><td>P${i}</td><td colspan="5">${pastille('ko', 'Hors ligne')}</td></tr>`).join('')}</table>`;
      }
      if (fourchettes) $('#fourch').innerHTML = tuilesFourchettes(fourchettes);

      barres($('#g-repas'), philos.map(p => ({ label: p.id, valeur: p.repas })));
      $('#violations').innerHTML = m.violations.length
        ? [...m.violations].reverse().map(v => `<li>${pastille('ko', 'Violation')} ${v}</li>`).join('')
        : `<li>${pastille('ok', 'Aucune violation')}</li>`;
      $('#evts').innerHTML = tableEvenements(m.derniersEvenements);

      if (cfg.type === 'naif') {
        const bloque = sup?.length && sup.every((d, i) => d === 'P' + i) && philos.every(p => p.etat === 'AFFAME');
        statut(bloque ? 'ko' : 'ok', bloque ? 'Interblocage' : 'En cours');
      } else if (cfg.type === 'gates') {
        statut('ok', 'En cours');
      } else {
        statut(m.violations.length ? 'ko' : 'ok', m.violations.length ? 'Exclusion mutuelle violée' : 'Exclusion mutuelle respectée');
      }
    },
  };
}

const pageServices = {
  structure: () => `<div class="grille">${kpi('k-enligne', 'Services en ligne', 'l4')}${kpi('k-horsligne', 'Services hors ligne', 'l4')}
    ${kpi('k-total', 'Services', 'l4')}<div class="l12 grille" id="parties" style="padding:0"></div></div>`,
  async maj() {
    const s = await (await fetch('/api/services')).json();
    const en = s.filter(x => x.enLigne).length;
    majKpi('k-enligne', en, en ? 'bon' : '');
    majKpi('k-horsligne', s.length - en, s.length - en ? 'alerte' : '');
    majKpi('k-total', s.length);
    const parties = [...new Set(s.map(x => x.partie))];
    $('#parties').innerHTML = parties.map(p => carte('l4', 'Partie ' + p, s.filter(x => x.partie === p).map(x =>
      `<div class="service"><span>${x.nom} <span class="port">:${x.port}</span></span>${x.enLigne ? pastille('ok', 'En ligne') : pastille('ko', 'Hors ligne')}</div>`).join(''))).join('');
    statut(en === s.length ? 'ok' : en ? 'neutre' : 'ko', `${en} / ${s.length} en ligne`);
  },
};

const CATEGORIES = { unitaires: 'Unitaire', integration: 'Intégration', concurrence: 'Concurrence', resilience: 'Résilience', superviseur: 'Partie 2', verrou: '3.1 / 3.2', jetons: 'Trace 3.3' };

const pageTests = {
  structure: () => `<div class="grille">
    ${carte('l12', 'Exécution', `<div class="execution"><button id="b-tests">Relancer les tests</button><span id="exec-etat"></span></div>
      <pre class="journal" id="exec-sortie"></pre>`)}
    ${kpi('k-tests', 'Tests')}${kpi('k-reussis', 'Réussis')}${kpi('k-echecs', 'Échecs')}${kpi('k-duree', 'Durée totale')}
    ${carte('l12', 'Résultats', '<div id="cas"></div>')}
  </div>`,
  async init() {
    $('#b-tests').onclick = async () => { await fetch('/api/tests/lancer', { method: 'POST' }); rafraichir(); };
  },
  async maj() {
    const x = await (await fetch('/api/tests/execution')).json();
    $('#b-tests').disabled = x.enCours;
    $('#b-tests').textContent = x.enCours ? 'Tests en cours…' : 'Relancer les tests';
    const duree = s => `${Math.round(s / 1000)} s`;
    $('#exec-etat').innerHTML = x.enCours ? pastille('neutre', `Maven exécute les tests depuis ${duree(Date.now() - x.debut)}`)
      : x.codeRetour === null ? ''
      : x.codeRetour === 0 ? pastille('ok', `Terminé en ${duree(x.fin - x.debut)}`)
      : pastille('ko', `Maven a échoué (code ${x.codeRetour})`);
    $('#exec-sortie').textContent = x.sortie.join(String.fromCharCode(10));
    $('#exec-sortie').hidden = !x.sortie.length;
    const t = await (await fetch('/api/tests')).json();
    const cas = t.cas, ok = cas.filter(c => c.reussi).length;
    majKpi('k-tests', cas.length);
    majKpi('k-reussis', ok, ok ? 'bon' : '');
    majKpi('k-echecs', cas.length - ok, cas.length - ok ? 'alerte' : '');
    majKpi('k-duree', nb(Math.round(cas.reduce((s, c) => s + c.secondes, 0) * 10) / 10) + ' s');
    $('#titre').textContent = 'Partie 4 · Tests' + (t.derniereExecution
      ? ` · exécutés le ${new Date(t.derniereExecution).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' })}` : '');
    statut(!cas.length ? 'neutre' : ok === cas.length ? 'ok' : 'ko', !cas.length ? 'Aucun résultat' : ok === cas.length ? 'Tous les tests passent' : 'Échecs');

    const categorie = c => CATEGORIES[c.paquet.split('.').pop()] ?? c.paquet;

    $('#cas').innerHTML = cas.length ? `<table><tr><th>Catégorie</th><th>Classe</th><th>Test</th><th>Durée</th><th>Résultat</th></tr>${
      cas.map(c => `<tr><td>${categorie(c)}</td><td>${c.classe}</td><td>${c.nom.replace('()', '')}</td><td>${nb(c.secondes)} s</td>
        <td>${c.reussi ? pastille('ok', 'Réussi') : pastille('ko', 'Échec')}</td></tr>`).join('')}</table>`
      : '<div class="vide">Aucun résultat : .\\mvnw.cmd install</div>';
  },
};

const COULEURS_WORKERS = ['#338ced', '#00a888', '#d28e05', '#e24d8b'];

function dessinerGraphe(el, g, chemin = [], traitePar = [...Array(g.k).keys()]) {
  const { n, k } = g, rayon = n > 30 ? 11 : 13;
  const ordre = [...Array(n).keys()].sort((a, b) => a % k - b % k || a - b);
  const L = el.clientWidth || 900, H = n > 30 ? 720 : 560, cx = L / 2, cy = H / 2, R = Math.min(L, H) / 2 - 70;
  const ecart = 0.3, pas = (2 * Math.PI - k * ecart) / Math.max(n, 1), pos = [];
  ordre.forEach((v, i) => {
    const a = -Math.PI / 2 + i * pas + (v % k) * ecart + ecart / 2;
    pos[v] = { x: cx + R * Math.cos(a), y: cy + R * Math.sin(a), a };
  });
  const dansChemin = new Set(chemin.slice(1).map((v, i) => chemin[i] + '-' + v));
  const surChemin = new Set(chemin);
  let arcs = '', cheminSvg = '';
  const vus = new Set();
  g.src.forEach((u, i) => {
    const v = g.dst[i], cle = u + '-' + v;
    if (vus.has(cle)) return;
    vus.add(cle);
    const actif = dansChemin.has(cle), classe = actif ? 'arc chemin' : chemin.length ? 'arc estompe' : 'arc';
    let d;
    if (u === v) {
      const p = pos[u], dx = Math.cos(p.a), dy = Math.sin(p.a);
      const x1 = p.x + rayon * Math.cos(p.a - 0.5), y1 = p.y + rayon * Math.sin(p.a - 0.5);
      const x2 = p.x + rayon * Math.cos(p.a + 0.5), y2 = p.y + rayon * Math.sin(p.a + 0.5);
      d = `M${x1},${y1} C${x1 + 34 * dx - 14 * dy},${y1 + 34 * dy + 14 * dx} ${x2 + 34 * dx + 14 * dy},${y2 + 34 * dy - 14 * dx} ${x2},${y2}`;
    } else {
      const a = pos[u], b = pos[v], dx = b.x - a.x, dy = b.y - a.y, l = Math.hypot(dx, dy) || 1;
      const mx = (a.x + b.x) / 2 - dy / l * 18, my = (a.y + b.y) / 2 + dx / l * 18;
      const lb = Math.hypot(b.x - mx, b.y - my) || 1;
      const fx = b.x - (b.x - mx) / lb * (rayon + 2), fy = b.y - (b.y - my) / lb * (rayon + 2);
      d = `M${a.x},${a.y} Q${mx},${my} ${fx},${fy}`;
    }
    const trace = `<path class="${classe}" d="${d}" marker-end="url(#fleche${actif ? '-chemin' : ''})"><title>${u} → ${v}</title></path>`;
    if (actif) cheminSvg += trace; else arcs += trace;
  });
  let noeuds = '';
  for (let v = 0; v < n; v++) {
    const p = pos[v], w = traitePar[v % k];
    const qui = w < 0 ? 'le Master P0' : `P${w + 1}` + (w !== v % k ? ` (à la place de P${v % k + 1}, hors service)` : '');
    noeuds += `<g data-tip="Nœud ${v} · traité par ${qui}${surChemin.has(v) ? ' · sur le chemin' : ''}">
      <circle cx="${p.x}" cy="${p.y}" r="${rayon}" fill="${w < 0 ? '#9c9c9c' : COULEURS_WORKERS[w]}" class="${surChemin.has(v) ? 'noeud chemin' : 'noeud'}"/>
      <text x="${p.x}" y="${p.y + 4}" text-anchor="middle" class="num">${v}</text></g>`;
  }
  let secteurs = '';
  for (let w = 0; w < k; w++) {
    const les = ordre.filter(v => v % k === w);
    if (!les.length) continue;
    const a = (pos[les[0]].a + pos[les[les.length - 1]].a) / 2;
    const reel = traitePar[w], texte = reel === w ? `P${w + 1}` : `P${w + 1} hors service → ${reel < 0 ? 'P0' : 'P' + (reel + 1)}`;
    const d = reel === w ? R + 42 : R + 70;
    secteurs += `<text x="${cx + d * Math.cos(a)}" y="${cy + d * Math.sin(a) + 4}" text-anchor="middle" class="secteur${reel === w ? '' : ' saute'}">${texte}</text>`;
  }
  const fleche = (id, c) => `<marker id="${id}" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
    <path d="M0,0 L10,5 L0,10 z" fill="${c}"/></marker>`;
  el.innerHTML = `<svg class="graphe" height="${H}"><defs>${fleche('fleche', '#7a7a7a')}${fleche('fleche-chemin', '#efefef')}</defs>
      ${arcs}${cheminSvg}${noeuds}${secteurs}</svg>
    <div class="legende">${COULEURS_WORKERS.slice(0, k).map((c, w) => `<span style="--c:${c}">traité par P${w + 1}</span>`).join('')}
      ${traitePar.includes(-1) ? '<span style="--c:#9c9c9c">traité par le Master P0</span>' : ''}
      ${chemin.length ? '<span style="--c:#efefef">chemin de s à t</span>' : ''}</div>`;
}

const MASTER = 8600;

function resultat(r, extra = '') {
  if (!r) return pastille('ko', 'Master P0 injoignable');
  document.querySelectorAll('.retards').forEach(x => x.classList.remove('retards'));
  const ligne = (l, v) => `<tr><td>${l}</td><td>${v}</td></tr>`;
  return `<table>${extra}
    ${ligne('Identique au séquentiel', r.identiqueAuSequentiel ? pastille('ok', 'Oui') : pastille('ko', 'Non'))}
    ${ligne('Temps réparti', nb(r.distribueMs) + ' ms')}${ligne('Temps séquentiel', nb(r.sequentielMs) + ' ms')}
    ${ligne('Tâches relancées', r.relances)}${ligne('Résultats en retard ignorés', `<span class="retards">${r.retardsIgnores}</span>`)}
    ${ligne('Tâches calculées par le Master', r.calculsLocaux)}${ligne('Envois évités (Worker hors service sauté)', r.sautes)}</table>`;
}

async function action(bouton, zone, appel) {
  bouton.disabled = true;
  $(zone).innerHTML = '<div class="vide">Calcul…</div>';
  try { await appel(); } finally { bouton.disabled = false; }
}

const REGLAGES = [['Normal', 0, 0], ['Lent', 3000, 0], ['En panne', 0, 1]];
async function reglerWorker(url, latenceMs, tauxEchec) {
  await api(url.split(':').pop(), `/api/reglages?latenceMs=${latenceMs}&tauxEchec=${tauxEchec}`, 'POST');
  rafraichir();
}

const pageMaster = {
  structure: () => `<div class="grille">
    ${kpi('k-workers', 'Workers en service (P1 à P4)')}${kpi('k-noeuds', 'Nœuds')}${kpi('k-arcs', 'Arcs')}${kpi('k-taches', 'Tâches traitées')}
    ${carte('l12', 'Philosophes : P0 est le Master, P1 à P4 sont les Workers', '<div class="tuiles" id="workers"></div>')}
    <div class="carte l12" id="carte-dessin" hidden><h2>Graphe (50 nœuds au plus) : chaque nœud a la couleur du Worker qui le traite</h2>
      <div id="dessin"></div><div class="detail" id="chemin-texte"></div></div>
    ${carte('l4', 'Graphe', `<div class="formulaire"><label>Nœuds<input id="n" value="10000"></label>
      <label>Arcs<input id="m" value="50000"></label><button id="b-graphe">Générer</button></div>`)}
    ${carte('l4', 'Degrés des nœuds', '<div class="formulaire"><button id="b-degres">Calculer</button></div><div id="r-degres"></div>')}
    ${carte('l4', 'Accessibilité s → t', `<div class="formulaire"><label>s<input id="s" value="0"></label>
      <label>t<input id="t" value="42"></label><button id="b-acces">Calculer</button></div><div id="r-acces"></div>`)}
  </div>`,
  chemin: [], horsService: [],
  async dessin(chemin = this.chemin) {
    this.chemin = chemin;
    const g = await api(MASTER, '/api/graphe');
    $('#carte-dessin').hidden = !g?.dessinable;
    if (!g?.dessinable) return;
    const urls = [...Array(g.k).keys()].map(i => `http://localhost:${MASTER + 1 + i}`);
    const traitePar = [...Array(g.k).keys()].map(p => {
      for (let e = 0; e < g.k; e++) if (!this.horsService.includes(urls[(p + e) % g.k])) return (p + e) % g.k;
      return -1;
    });
    dessinerGraphe($('#dessin'), g, chemin, traitePar);
    $('#chemin-texte').textContent = chemin.length ? 'Chemin trouvé : ' + chemin.join(' → ') : '';
  },
  init() {
    this.chemin = [];
    this.dessin();
    $('#b-graphe').onclick = async () => {
      await api(MASTER, `/api/graphe?n=${$('#n').value}&m=${$('#m').value}`, 'POST');
      $('#r-degres').innerHTML = $('#r-acces').innerHTML = '';
      await this.dessin([]);
      this.maj();
    };
    $('#b-degres').onclick = e => action(e.target, '#r-degres', async () => {
      const r = await api(MASTER, '/api/degres', 'POST');
      const extrait = (r?.extrait ?? []).map(x => x.match(/noeud (\d+) : sortant (\d+), entrant (\d+)/));
      $('#r-degres').innerHTML = resultat(r) + (extrait.length ? `<table style="margin-top:12px"><tr><th>Nœud</th><th>Sortant</th><th>Entrant</th></tr>${
        extrait.map(x => `<tr><td>${x[1]}</td><td>${x[2]}</td><td>${x[3]}</td></tr>`).join('')}</table>` : '');
    });
    $('#b-acces').onclick = e => action(e.target, '#r-acces', async () => {
      const r = await api(MASTER, `/api/accessibilite?s=${$('#s').value}&t=${$('#t').value}`, 'POST');
      $('#r-acces').innerHTML = r ? resultat(r, `<tr><td>t accessible depuis s</td><td>${r.accessible ? pastille('ok', 'Oui') : pastille('neutre', 'Non')}</td></tr>
        <tr><td>Niveaux parcourus</td><td>${r.niveaux}</td></tr><tr><td>Nœuds visités</td><td>${nb(r.visites)}</td></tr>
        ${r.accessible ? `<tr><td>Chemin</td><td>${r.chemin.join(' → ')}</td></tr>` : ''}`) : resultat(null);
      if (r) await this.dessin(r.chemin);
    });
  },
  async maj() {
    const e = await api(MASTER, '/api/etat');
    if (!e) { horsLigne(); $('#workers').innerHTML = ''; return; }
    const ws = e.workers, en = ws.filter(w => typeof w.etat !== 'string');
    const service = en.filter(w => !e.horsService.includes(w.url));
    majKpi('k-workers', `${service.length} / ${ws.length}`, service.length === ws.length ? 'bon' : 'alerte');
    majKpi('k-noeuds', nb(e.noeuds));
    majKpi('k-arcs', nb(e.arcs));
    majKpi('k-taches', nb(en.reduce((s, w) => s + w.etat.taches, 0)));
    document.querySelectorAll('.retards').forEach(x => x.textContent = e.retardsIgnores);
    if (e.horsService.join() !== this.horsService.join()) {
      this.horsService = e.horsService;
      this.dessin();
    }
    const master = `<div class="tuile PENSE"><div class="nom">${e.id} · Master</div>
        <div style="margin-top:8px">${pastille('ok', 'En ligne')}</div>
        <div class="detail">répartit le graphe et rassemble les résultats</div></div>`;
    $('#workers').innerHTML = master + ws.map((w, i) => typeof w.etat === 'string'
      ? `<div class="tuile"><div class="nom">P${i + 1} · Worker</div><div style="margin-top:8px">${pastille('ko', 'Hors ligne')}</div></div>`
      : `<div class="tuile ${e.horsService.includes(w.url) ? 'hors-service' : w.etat.latenceMs || w.etat.tauxEchec ? 'prise' : 'MANGE'}"><div class="nom">${w.etat.id} · Worker</div>
          <div style="margin-top:8px">${e.horsService.includes(w.url) ? pastille('ko', 'Sauté par le Master') : pastille('ok', 'En ligne')}</div>
          <div class="detail">${nb(w.etat.taches)} tâches · latence ${nb(w.etat.latenceMs)} ms · échec ${nb(w.etat.tauxEchec * 100)} %</div>
          <div class="reglages">${REGLAGES.map(([nom, lat, taux]) => `<button class="${w.etat.latenceMs === lat && w.etat.tauxEchec === taux ? '' : 'secondaire'}"
            onclick="reglerWorker('${w.url}', ${lat}, ${taux})">${nom}</button>`).join('')}</div></div>`).join('');
    statut(service.length ? 'ok' : 'ko', service.length === ws.length ? 'Tous les Workers en service'
      : `${service.length} / ${ws.length} Workers en service` + (service.length ? '' : ' : le Master calcule seul'));
  },
};

const MONITEUR = 8070;
const PAGES = {
  services: ['Services', pageServices],
  p1: ['Partie 1 · Philosophes gâtés', pagePhilosophes({ moniteur: MONITEUR, type: 'gates' })],
  p2: ['Partie 2 · Superviseur naïf', pagePhilosophes({ moniteur: MONITEUR, superviseur: 8090, type: 'naif' })],
  p31: ['Partie 3.1 · Section critique sans verrou', pagePhilosophes({ moniteur: MONITEUR, superviseur: 8091, type: 'verrou' })],
  p32: ['Partie 3.2 · Section critique avec verrou', pagePhilosophes({ moniteur: MONITEUR, superviseur: 8091, type: 'verrou' })],
  p33: ['Partie 3.3 · Protocole à jetons', pagePhilosophes({ moniteur: MONITEUR, type: 'jetons', philosophes: [8401, 8402, 8403, 8404, 8405] })],
  p4: ['Partie 4 · Tests', pageTests],
  p5: ['Partie 5 · Master-Worker', pageMaster],
};

const LANCABLES = ['p1', 'p2', 'p31', 'p32', 'p33', 'p5'];
let active = '', erreurs = [], commandes = 0;
let courante = null, cleCourante = null, enCours = false;

async function commandePartie(url) {
  commandes++;
  try {
    const r = await (await fetch(url, { method: 'POST' })).json();
    active = r.active;
    erreurs = r.erreurs;
  } catch {  }
  $('#contenu').innerHTML = courante.structure();
  await courante.init?.();
  majBouton();
  rafraichir();
}

function majBouton() {
  const b = $('#b-partie'), lancee = active === cleCourante;
  b.hidden = !LANCABLES.includes(cleCourante);
  b.textContent = lancee ? 'Arrêter' : 'Lancer';
  b.className = lancee ? 'secondaire' : '';
  b.onclick = () => commandePartie(lancee ? '/api/parties/arreter' : `/api/parties/${cleCourante}/lancer`);
}

function horsLigne() {
  statut('ko', erreurs.length ? 'Services non démarrés : attendez puis « Lancer »' : 'Service hors ligne');
}

async function afficher() {
  const cle = PAGES[location.hash.slice(1)] ? location.hash.slice(1) : 'services';
  const [titre, page] = PAGES[cle];
  courante = page;
  cleCourante = cle;
  document.querySelectorAll('#menu a').forEach(a => a.classList.toggle('actif', a.dataset.page === cle));
  $('#titre').textContent = titre;
  statut('', '');
  if (LANCABLES.includes(cle) && active !== cle) {
    await commandePartie(`/api/parties/${cle}/lancer`);
    return;
  }
  $('#contenu').innerHTML = page.structure();
  majBouton();
  await page.init?.();
  rafraichir();
}

async function rafraichir() {
  if (enCours) return;
  enCours = true;
  const page = courante;
  try {
    const n = commandes, lu = (await (await fetch('/api/parties')).json()).active;
    if (n === commandes) active = lu;
    majBouton();
    if (LANCABLES.includes(cleCourante) && active !== cleCourante) statut('neutre', 'En pause');
    else await page.maj();
  } catch (e) { console.error(e); } finally { enCours = false; }
}

async function compteurs() {
  try {
    const s = await (await fetch('/api/services')).json();
    document.querySelectorAll('.compte').forEach(c => {
      const p = c.dataset.partie;
      const l = p === '*' ? s : s.filter(x => x.partie === p || (p !== '5' && x.partie === 'Moniteur'));
      const en = l.filter(x => x.enLigne).length;
      c.textContent = `${en}/${l.length}`;
      c.title = `${en} service(s) en ligne sur ${l.length} : ${l.map(x => x.nom).join(', ')}`;
      c.className = 'compte ' + (en === l.length ? 'ok' : en === 0 ? 'ko' : '');
    });
  } catch {  }
}

window.addEventListener('hashchange', afficher);
setInterval(() => { if (courante !== pageTests) rafraichir(); }, 1000);
setInterval(() => { if (courante === pageTests) rafraichir(); }, 2000);
setInterval(compteurs, 3000);
compteurs();
afficher();
