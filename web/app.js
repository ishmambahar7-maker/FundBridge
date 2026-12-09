// FundBridge frontend.
// This file only SHOWS what the Java backend returns and SENDS the user's clicks to it.
// Every rule, calculation and file operation happens in Java (ApiHandler and the managers).

"use strict";

// =====================================================================
//  State and helpers
// =====================================================================

const state = {
  token: "",
  user: null,       // {username, fullName, role, ...}
  legal: null,      // legal texts, sectors, checklist, report reasons
  view: "",         // which screen is showing
};

function saveToken(token) {
  state.token = token;
  try { sessionStorage.setItem("fbToken", token); } catch (e) { /* storage blocked: keep it in memory */ }
}

function loadToken() {
  try { return sessionStorage.getItem("fbToken") || ""; } catch (e) { return ""; }
}

/** Sends one request to Java: POST /api/<name> with the fields as a form. Returns the JSON reply. */
async function api(name, data) {
  const body = new URLSearchParams();
  for (const key in (data || {})) {
    const v = data[key];
    if (v !== undefined && v !== null) body.append(key, String(v));
  }
  let reply;
  try {
    const res = await fetch("/api/" + name, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded", "X-Token": state.token },
      body: body.toString(),
    });
    reply = await res.json();
  } catch (e) {
    reply = { ok: false, exception: "ConnectionError", error: "Cannot reach the FundBridge server. Is Main still running?" };
  }
  if (!reply.ok && reply.exception === "AuthenticationException" && reply.error === "Please log in again.") {
    state.user = null;
    saveToken("");
    renderLogin();
  }
  return reply;
}

/** Makes user text safe to put inside HTML. */
function esc(text) {
  return String(text === undefined || text === null ? "" : text)
    .replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&#39;");
}

/** Display only: Java already rounded the numbers. */
function money(n) {
  return "$" + Number(n || 0).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}
function money0(n) {
  return "$" + Number(n || 0).toLocaleString("en-US", { maximumFractionDigits: 0 });
}

function $(id) { return document.getElementById(id); }
function app() { return $("app"); }

function pill(text, cls) {
  return `<span class="pill ${esc(cls || text)}">${esc(text)}</span>`;
}

function typeLabel(t) {
  if (t === "REVENUE_SHARE") return "Revenue share";
  if (t === "EQUITY") return "Equity";
  return t;
}

function verificationLabel(v) {
  if (v === "BUSINESS") return "Business verified";
  if (v === "IDENTITY") return "Identity verified";
  return "Unverified";
}

// ---------- Toast, modal and the exception dialog ----------

let toastTimer = null;
function toast(msg) {
  const t = $("toast");
  t.textContent = msg;
  t.classList.remove("hidden");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.classList.add("hidden"), 3800);
}

function openModal(html) {
  $("modal-box").innerHTML = html;
  $("modal").classList.remove("hidden");
  const first = $("modal-box").querySelector("input, textarea, select, button");
  if (first) first.focus();
}

function closeModal() {
  $("modal").classList.add("hidden");
  $("modal-box").innerHTML = "";
}

$("modal").addEventListener("click", (e) => { if (e.target.id === "modal") closeModal(); });

/** Shows a failed reply. The custom exception's class name is shown so each one can be seen being caught. */
function showError(reply) {
  openModal(`
    <h2>Something needs fixing</h2>
    <div class="exception-name">${esc(reply.exception || "Error")} caught</div>
    <p class="msg">${esc(reply.error)}</p>
    <div class="actions"><button class="primary" onclick="closeModal()">OK</button></div>`);
}

/** Asks before an important action. onYes runs if the user confirms. */
function confirmBox(title, text, yesLabel, onYes, danger) {
  openModal(`
    <h2>${esc(title)}</h2>
    <p>${esc(text)}</p>
    <div class="actions">
      <button onclick="closeModal()">Cancel</button>
      <button id="confirm-yes" class="${danger ? "danger" : "primary"}">${esc(yesLabel)}</button>
    </div>`);
  $("confirm-yes").onclick = () => { closeModal(); onYes(); };
}

/** Runs an action reply: error dialog if it failed, otherwise a toast and a refresh. */
async function doAction(name, data, after) {
  const r = await api(name, data);
  if (!r.ok) { showError(r); return null; }
  if (r.message) toast(r.message);
  if (after) after(r);
  return r;
}

// =====================================================================
//  Header and start-up
// =====================================================================

function renderHeader() {
  const u = state.user;
  let nav = "";
  if (u && u.role === "INVESTOR") {
    nav = `<nav>
      <button class="${state.view === "browse" ? "on" : ""}" onclick="renderBrowse()">Browse</button>
      <button class="${state.view === "wallet" ? "on" : ""}" onclick="renderWallet()">Wallet</button>
    </nav>`;
  } else if (u && u.role === "FOUNDER") {
    nav = `<nav>
      <button class="${state.view === "browse" ? "on" : ""}" onclick="renderBrowse()">Browse</button>
      <button class="${state.view === "founder" || state.view === "form" ? "on" : ""}" onclick="renderFounder()">My campaigns</button>
    </nav>`;
  }
  $("top").innerHTML = `
    <div class="bar">
      <button class="logo" onclick="goHome()" aria-label="FundBridge home">Fund<span>Bridge</span></button>
      ${nav}
      <span class="spacer"></span>
      <span class="chip" title="The simulated platform date">Platform date: ${esc(state.legal ? state.legal.today : "")}</span>
      ${u ? `<span class="chip">${esc(u.fullName)} · ${esc(u.role === "INVESTOR" ? u.investorType : u.role.charAt(0) + u.role.slice(1).toLowerCase())}</span>
             <button class="ghost small" onclick="logout()">Log out</button>` : ""}
    </div>`;
}

async function refreshLegal() {
  const r = await api("legal", {});
  if (r.ok) state.legal = r;
}

function goHome() {
  if (!state.user) return renderLogin();
  if (state.user.role === "ADMIN") return renderAdmin("queue");
  return renderBrowse();   // investors and founders both start on the marketplace
}

/** The Back link on a campaign page returns to where the user came from. */
function goBack() {
  if (state.from === "founder") return renderFounder();
  if (state.from === "wallet") return renderWallet();
  if (state.from === "admin") return renderAdmin("campaigns");
  return goHome();
}

async function start() {
  await refreshLegal();
  const saved = loadToken();
  if (saved) {
    state.token = saved;
    const r = await api("me", {});
    if (r.ok) { state.user = r.user; return goHome(); }
  }
  renderLogin();
}

// =====================================================================
//  Login and register
// =====================================================================

function renderLogin() {
  state.view = "login";
  state.user = null;
  renderHeader();
  app().innerHTML = `
    <div class="auth">
      <div class="hero">
        <h1>Back the startups you believe in</h1>
        <p class="muted">Startups raise money from many small investors. An AI analyst helps every investor judge the deal.</p>
      </div>
      <form class="card" id="login-form">
        <h2>Log in</h2>
        <label for="li-user">Username</label>
        <input id="li-user" autocomplete="username" required>
        <label for="li-pass">Password</label>
        <input id="li-pass" type="password" autocomplete="current-password" required>
        <div class="row" style="margin-top:18px">
          <button class="primary" type="submit">Log in</button>
          <button type="button" class="link" onclick="renderRegister()">Create an account</button>
        </div>
        <hr>
        <div class="demo muted">Demo accounts (password <b>demo123</b>, admin <b>admin123</b>):<br>
          <button type="button" onclick="demoLogin('ishmam')">ishmam · retail investor</button>
          <button type="button" onclick="demoLogin('pro')">pro · professional</button>
          <button type="button" onclick="demoLogin('aisha')">aisha · founder</button>
          <button type="button" onclick="demoLogin('ben')">ben · founder</button>
          <button type="button" onclick="demoLogin('admin')">admin</button>
        </div>
      </form>
    </div>`;
  $("login-form").onsubmit = (e) => { e.preventDefault(); login($("li-user").value, $("li-pass").value); };
}

function demoLogin(username) {
  $("li-user").value = username;
  $("li-pass").value = username === "admin" ? "admin123" : "demo123";
}

async function login(username, password) {
  const r = await api("login", { username, password });
  if (!r.ok) return showError(r);
  saveToken(r.token);
  state.user = r.user;
  goHome();
}

async function logout() {
  await api("logout", {});
  saveToken("");
  state.user = null;
  renderLogin();
}

function renderRegister() {
  state.view = "register";
  renderHeader();
  const terms = state.legal ? state.legal.platformTerms : "";
  app().innerHTML = `
    <div class="auth">
      <form class="card" id="reg-form">
        <h2>Create an account</h2>
        <label for="rg-role">I am a</label>
        <select id="rg-role">
          <option value="INVESTOR">Investor</option>
          <option value="FOUNDER">Founder raising money</option>
        </select>
        <label for="rg-name">Full name</label>
        <input id="rg-name" autocomplete="name">
        <label for="rg-user">Username <span class="hint">(3 to 20 letters or digits)</span></label>
        <input id="rg-user" autocomplete="username">
        <label for="rg-pass">Password <span class="hint">(at least 6 characters)</span></label>
        <input id="rg-pass" type="password" autocomplete="new-password">
        <div id="investor-fields">
          <label for="rg-type">Investor type</label>
          <select id="rg-type">
            <option value="RETAIL">Retail investor (limit: 10% of income per 12 months)</option>
            <option value="PROFESSIONAL">Professional investor (no investment limits)</option>
          </select>
          <label for="rg-income">Declared annual income (USD)</label>
          <input id="rg-income" inputmode="decimal" placeholder="e.g. 24000">
        </div>
        <p class="section-title">Platform terms</p>
        <div class="terms">${esc(terms)}</div>
        <label class="check"><input type="checkbox" id="rg-terms"> I have read and accept the FundBridge platform terms.</label>
        <div class="row" style="margin-top:14px">
          <button class="primary" type="submit">Create account</button>
          <button type="button" class="link" onclick="renderLogin()">Back to log in</button>
        </div>
      </form>
    </div>`;
  $("rg-role").onchange = () => $("investor-fields").classList.toggle("hidden", $("rg-role").value !== "INVESTOR");
  $("reg-form").onsubmit = async (e) => {
    e.preventDefault();
    const r = await api("register", {
      role: $("rg-role").value, fullName: $("rg-name").value, username: $("rg-user").value,
      password: $("rg-pass").value, investorType: $("rg-type").value, income: $("rg-income").value,
      terms: $("rg-terms").checked,
    });
    if (!r.ok) return showError(r);
    const newName = $("rg-user").value;
    toast(r.message);
    renderLogin();
    $("li-user").value = newName;
  };
}

// =====================================================================
//  Shared pieces: campaign card and the full application view
// =====================================================================

/** The progress bar: green fill = raised / maximum, dark tick = where the minimum target is. */
function progressBar(card) {
  const fill = Math.min(100, card.percentOfMax || 0);
  const minAt = card.maximum > 0 ? Math.min(100, card.minTarget / card.maximum * 100) : 0;
  return `<div class="progress" title="Raised ${money0(card.raised)} of ${money0(card.maximum)} maximum">
            <div class="fill" style="width:${fill}%"></div>
            <div class="min" style="left:${minAt}%" title="Minimum target"></div>
          </div>
          <div class="row small muted" style="justify-content:space-between">
            <span><b style="color:var(--ink)">${money0(card.raised)}</b> raised · ${Math.round(card.percentOfMin)}% of minimum</span>
            <span>max ${money0(card.maximum)}</span>
          </div>`;
}

function daysText(card) {
  if (card.status === "EXITED") return "Sold " + card.exitDate;
  if (card.status === "SHUT_DOWN") return "Closed " + card.exitDate;
  if (card.status === "FUNDED" && card.fundedDate) return "Funded " + card.fundedDate;
  if (card.status === "CLOSING") return "Closing " + card.noticeEnd;
  if (card.status === "LIVE" || card.status === "PAUSED") return card.daysLeft + " days left";
  if (!card.deadline) return card.daysLeft + "-day campaign";
  return "Ended " + card.deadline;
}

function campaignCard(card, extra, clickable) {
  return `
    <article class="card camp ${clickable ? "click" : ""}" ${clickable ? `onclick="renderCampaign('${esc(card.id)}')"` : ""}>
      <div class="row" style="justify-content:space-between">
        <div class="row">${pill(card.status)} ${pill(typeLabel(card.type), "type")} ${card.full ? pill("FULLY FUNDED", "FUNDED") : ""}</div>
        <span class="small muted">${esc(card.id)}</span>
      </div>
      <div>
        <h3>${esc(card.company || "Untitled draft")}</h3>
        <p class="muted small">${esc(card.tagline || "No tagline yet")}</p>
      </div>
      <div class="row small">
        <span class="muted">${esc(card.sector || "No sector")}</span>
        ${pill(verificationLabel(card.verification), card.verification)}
        ${card.risk ? pill("AI risk: " + card.risk, card.risk) : ""}
      </div>
      ${card.status === "DRAFT" ? `<p class="small muted">Application in progress: fill in all 5 steps, then submit it for review.</p>` : `
      ${progressBar(card)}
      <div class="facts">
        <div><b>${money0(card.minTarget)}</b>minimum</div>
        <div><b>${esc(daysText(card).split(" ")[0])}</b>${esc(daysText(card).split(" ").slice(1).join(" "))}</div>
        <div><b>${card.investors}</b>investors</div>
      </div>
      <p class="small muted">${esc(card.terms)}</p>`}
      ${extra || ""}
    </article>`;
}

/** Every section of the listing application, as shown to investors and the admin. */
function applicationView(c) {
  const card = c.card;
  const founders = c.founders.map(f => `<li><b>${esc(f.name)}</b>, ${esc(f.role)} · <a href="${esc(f.link)}" target="_blank" rel="noopener">profile</a></li>`).join("");
  const owners = c.owners.map(o => `<li>${esc(o.name)}: ${esc(o.percent)}%</li>`).join("");
  const funds = c.funds.map(f => `<tr><td>${esc(f.item)}</td><td class="num">${money(f.amount)}</td></tr>`).join("");
  const revenue = card.stage === "REVENUE"
    ? `<dt>Revenue (last 3 months)</dt><dd>${money(c.revenue[0])} · ${money(c.revenue[1])} · ${money(c.revenue[2])}
         <span class="muted small">(average ${money(c.averageRevenue)}/month, growth ${Number(c.revenueGrowth).toFixed(1)}%)</span>
         ${barChart(c.revenue, ["3 months ago", "2 months ago", "Last month"])}</dd>
       <dt>Revenue evidence</dt><dd><a href="${esc(c.evidenceLink)}" target="_blank" rel="noopener">${esc(c.evidenceLink)}</a></dd>`
    : "";
  return `
    <p class="section-title">Pitch</p>
    <p>${esc(c.problem)}</p>
    <dl class="kv" style="margin-top:12px">
      <dt>Product</dt><dd><a href="${esc(c.productLink)}" target="_blank" rel="noopener">${esc(c.productLink)}</a></dd>
      <dt>Customers or users</dt><dd>${Number(c.customers).toLocaleString("en-US")}</dd>
      ${revenue}
    </dl>

    <p class="section-title">Deal</p>
    <dl class="kv">
      <dt>Terms</dt><dd>${esc(card.terms)}</dd>
      <dt>Valuation multiple</dt><dd>${esc(c.valuationMultiple)}</dd>
      <dt>Minimum target</dt><dd>${money(card.minTarget)} <span class="muted small">(all-or-nothing: refunded if not reached)</span></dd>
      <dt>Maximum</dt><dd>${money(card.maximum)}</dd>
      <dt>Minimum investment</dt><dd>${money(card.minInvestment)}</dd>
      <dt>Duration</dt><dd>${esc(c.durationDays)} days${card.deadline ? " · deadline " + esc(card.deadline) : ""}</dd>
    </dl>

    <p class="section-title">Use of funds</p>
    <table><tbody>${funds}</tbody></table>

    <p class="section-title">Company</p>
    <dl class="kv">
      <dt>Registered name</dt><dd>${esc(card.company)}</dd>
      <dt>Registration number</dt><dd>${esc(c.regNo)} (${esc(c.country)}, ${esc(c.regDate)})</dd>
      <dt>Website</dt><dd><a href="${esc(c.website)}" target="_blank" rel="noopener">${esc(c.website)}</a></dd>
      <dt>Sector and stage</dt><dd>${esc(card.sector)} · ${card.stage === "REVENUE" ? "Earning revenue" : "Prototype"}</dd>
      <dt>Raised before</dt><dd>${esc(c.raisedBefore)}</dd>
      <dt>Existing debts</dt><dd>${esc(c.debts)}</dd>
      <dt>Current owners</dt><dd><ul style="margin:0;padding-left:18px">${owners}</ul></dd>
    </dl>

    <p class="section-title">Founders</p>
    <ul style="margin:0;padding-left:18px">${founders}</ul>
    <p class="small" style="margin-top:6px">Past failed company or legal dispute:
      <b>${c.pastIssues ? "Yes" : "No"}</b>${c.pastIssues ? " · " + esc(c.pastIssuesNote) : ""}</p>

    <p class="section-title">Risks stated by the founder</p>
    <ol style="margin:0;padding-left:20px">${c.risks.map(r => `<li>${esc(r)}</li>`).join("")}</ol>`;
}

/** An AI panel: "Analysing..." while Java calls the API, then the parsed result or the fallback. */
async function runAI(boxId, name, data, title) {
  const box = $(boxId);
  if (!box) return;
  box.innerHTML = `<h3>${esc(title)}</h3><p class="muted" style="margin-top:8px"><span class="spin"></span>Analysing...</p>`;
  const r = await api(name, data);
  if (!$(boxId)) return;   // the user left the page while waiting
  if (!r.ok) {
    if (r.exception === "AIServiceException") {
      box.innerHTML = `<h3>${esc(title)}</h3>
        <div class="exception-name" style="margin-top:8px">AIServiceException caught</div>
        <p>${esc(r.error)}</p><p class="small muted">${esc(r.detail || "")}</p>`;
    } else {
      box.innerHTML = `<h3>${esc(title)}</h3><p class="err">${esc(r.error)}</p>`;
    }
    return;
  }
  let body = "";
  if (r.formatted && r.sections.length > 0) {
    body = `<div class="sections">` + r.sections.map(s => `
      <div><b>${esc(s.name)}</b><ul>${s.items.map(i => `<li>${esc(i)}</li>`).join("")}</ul></div>`).join("") + `</div>`;
  } else {
    body = `<p class="raw" style="margin-top:10px">${esc(r.raw)}</p>`;
  }
  const badgeClass = r.badge === "REVIEW CAREFULLY" ? "REVIEW" : r.badge;
  const showBadge = r.badge !== "Explained" && r.badge !== "Answer";
  box.innerHTML = `
    <div class="row" style="justify-content:space-between">
      <h3>${esc(title)}</h3>${showBadge ? pill(r.badge, badgeClass) : ""}
    </div>
    ${body}
    <p class="disclaimer">${esc(r.disclaimer)}</p>`;
  return r;
}

// =====================================================================
//  Campaign page (shared; investor parts are added in renderCampaignInvestor)
// =====================================================================

async function renderCampaign(id) {
  if (state.view !== "campaign") state.from = state.view;
  state.view = "campaign";
  renderHeader();
  const r = await api("campaign", { id });
  if (!r.ok) return showError(r);
  const c = r.campaign;
  const card = c.card;
  const role = state.user.role;

  let side = `
    <div class="card stack">
      <div class="row">${pill(card.status)} ${pill(typeLabel(card.type), "type")} ${pill(verificationLabel(card.verification), card.verification)}</div>
      <div><span class="bignum">${money0(card.raised)}</span> <span class="muted">raised from ${card.investors} investors</span></div>
      ${progressBar(card)}
      <p class="small muted">${esc(daysText(card))}</p>
      ${card.status === "CLOSING" ? `<div class="notice amber small">The founder closed early. Investors can cancel until ${esc(card.noticeEnd)}.</div>` : ""}
      ${card.status === "EXITED" ? `<div class="notice green small"><b>Company sold</b> on ${esc(card.exitDate)} at a ${money0(card.exitValuation)} valuation. Every holder was paid out.</div>` : ""}
      ${card.status === "SHUT_DOWN" ? `<div class="notice red small"><b>Company shut down</b> on ${esc(card.exitDate)}. Holdings were written off.</div>` : ""}
      ${card.full ? `<div class="notice blue small"><b>Fully funded:</b> this campaign has reached its maximum and takes no more money.</div>` : ""}
      ${card.adminNote ? `<div class="notice amber small">${esc(card.adminNote)}</div>` : ""}
      <div id="side-actions"></div>
    </div>`;
  if (r.capTable && r.capTable.length > 0) {
    side += `<div class="card" style="margin-top:16px"><h3>Cap table</h3>
             <p class="small muted" style="margin:4px 0 10px">Investor names are never shown.</p>
             ${capTableHtml(r.capTable)}</div>`;
  }
  side += `<div id="ai-panels"></div>`;

  app().innerHTML = `
    <button class="link" onclick="goBack()">&larr; Back</button>
    <div class="head" style="margin-top:8px">
      <div><h1>${esc(card.company)}</h1><p class="muted">${esc(card.tagline)}</p></div>
      <span class="muted small">${esc(card.id)} · ${esc(card.sector)}</span>
    </div>
    <div class="split">
      <div class="stack">
        <div class="card">${applicationView(c)}</div>
        ${r.updates && r.updates.length > 0 ? `<div class="card"><h3>Updates from the founder</h3><div class="stack" style="margin-top:10px">${updatesHtml(r.updates, false)}</div></div>` : ""}
        ${trackRecordHtml(r.trackRecord, c)}
        <div id="market-box"></div>
      </div>
      <div class="sticky">${side}</div>
    </div>`;

  if (r.market && (card.status === "FUNDED" || card.status === "EXITED")) renderMarket(card, r.market);

  if (role === "INVESTOR") {
    renderCampaignInvestor(c, r);
  } else if (role === "ADMIN" || card.founder) {   // card.founder is only sent to the owner and the admin
    $("side-actions").innerHTML = `<button onclick="doAction('campaignReport', {id:'${esc(card.id)}'})">Save campaign report</button>`;
  } else {
    $("side-actions").innerHTML = `<p class="small muted">You are viewing as a founder. Only investors can invest, report or use the AI analyst.</p>`;
  }
}

/** rows[0] is the header; the TOTAL row is shown in bold. */
function capTableHtml(rows) {
  const head = rows[0].map((h, i) => `<th class="${i > 0 ? "num" : ""}">${esc(h)}</th>`).join("");
  const body = rows.slice(1).map(row => `<tr ${row[0] === "TOTAL" ? 'style="font-weight:700"' : ""}>
      ${row.map((cell, i) => `<td class="${i > 0 ? "num" : ""}">${esc(cell)}</td>`).join("")}</tr>`).join("");
  return `<div class="tablewrap"><table class="small"><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table></div>`;
}

// =====================================================================
//  Founder dashboard
// =====================================================================

async function renderFounder() {
  state.view = "founder";
  renderHeader();
  const r = await api("myCampaigns", {});
  if (!r.ok) return showError(r);
  const cards = r.campaigns.map(card => campaignCard(card, founderActions(card), false)).join("");
  app().innerHTML = `
    <div class="head">
      <div><h1>My campaigns</h1><p class="muted">Fill in a listing application, get it approved, then launch it when you are ready.</p></div>
      <button class="primary" onclick="newCampaign()">+ New campaign</button>
    </div>
    ${r.campaigns.length === 0 ? `<div class="card"><p>You have no campaigns yet. Press <b>New campaign</b> to start your listing application.</p></div>` : `<div class="grid">${cards}</div>`}`;
}

function founderActions(card) {
  const id = esc(card.id);
  let html = "";
  if (card.rejectReason) {
    html += `<div class="notice red small"><b>${card.rejectReason.indexOf("Approval expired") === 0 ? "" : "Rejected: "}</b>${esc(card.rejectReason)}</div>`;
  }
  if (card.status === "PENDING") html += `<div class="notice amber small">Waiting for the FundBridge review.</div>`;
  if (card.status === "APPROVED") {
    html += `<div class="notice green small">Approved on ${esc(card.approvedDate)}. Launch within 30 days or the approval expires.</div>`;
  }
  if (card.status === "FUNDED") {
    html += `<div class="notice green small">Funded! You received ${money(card.raised - card.platformFee)} (${money(card.raised)} minus the 5% fee of ${money(card.platformFee)}).</div>`;
  }
  html += `<div class="row">`;
  if (card.status === "DRAFT") html += `<button class="primary small" onclick="renderForm('${id}', 1)">${card.company ? "Continue editing" : "Start the application"}</button>`;
  if (card.status === "APPROVED") html += `<button class="primary small" onclick="launchCampaign('${id}')">Launch now</button>`;
  if (card.status === "LIVE" && card.raised >= card.minTarget) html += `<button class="small" onclick="closeEarly('${id}')">Close early</button>`;
  if (card.status === "DRAFT" || card.status === "APPROVED" || card.status === "LIVE") {
    html += `<button class="danger small" onclick="withdrawCampaign('${id}')">Withdraw</button>`;
  }
  if (card.status !== "DRAFT") html += `<button class="small" onclick="renderCampaign('${id}')">View page</button>`;
  if (["LIVE", "CLOSING", "PAUSED", "FUNDED", "EXITED"].indexOf(card.status) >= 0) {
    html += `<button class="small" onclick="updateDialog('${id}', '${esc(card.company)}')">Post update</button>`;
  }
  if (card.status === "FUNDED" && card.type === "REVENUE_SHARE") html += `<button class="small" onclick="payMonthDialog('${id}')">Record monthly revenue</button>`;
  html += `</div>`;
  return html;
}

async function newCampaign() {
  const r = await api("newCampaign", {});
  if (!r.ok) return showError(r);
  renderForm(r.id, 1);
}

function launchCampaign(id) {
  confirmBox("Launch this campaign?", "It goes LIVE today and the deadline counts from today. Once live it can no longer be edited.",
    "Launch", () => doAction("launch", { id }, renderFounder));
}

function closeEarly(id) {
  confirmBox("Close early?", "You have reached the minimum target. Investors get a 2-day notice period to cancel, then the campaign becomes FUNDED.",
    "Close early", () => doAction("closeEarly", { id }, renderFounder));
}

function withdrawCampaign(id) {
  confirmBox("Withdraw this campaign?", "It will be WITHDRAWN and every investor is refunded in full. This cannot be undone.",
    "Withdraw", () => doAction("withdraw", { id }, renderFounder), true);
}

function payMonthDialog(id) {
  openModal(`
    <h2>Record monthly revenue</h2>
    <p class="muted">Java pays each investor their share of this month's revenue, capped at what they are still owed.</p>
    <label for="pm-rev">Revenue this month (USD)</label><input id="pm-rev" inputmode="decimal">
    <div class="actions"><button onclick="closeModal()">Cancel</button><button class="primary" id="pm-go">Pay investors</button></div>`);
  $("pm-go").onclick = async () => {
    const r = await doAction("payMonth", { id, revenue: $("pm-rev").value });
    if (r) { closeModal(); renderFounder(); }
  };
}

// =====================================================================
//  Listing application form (5 steps)
// =====================================================================

const form = { id: "", step: 1, c: null, errors: [] };

async function renderForm(id, step) {
  state.view = "form";
  renderHeader();
  form.id = id;
  form.step = step;
  form.errors = [];
  const r = await api("campaign", { id });
  if (!r.ok) return showError(r);
  form.c = r.campaign;
  drawForm();
}

/** One form field: label, the error above the box (if any), then the box. */
function field(name, label, inputHtml, hint) {
  const e = form.errors.find(x => x.field === name);
  return `<div class="field ${e ? "bad" : ""}" data-field="${name}">
    <label for="f-${name}">${esc(label)} ${hint ? `<span class="hint">${esc(hint)}</span>` : ""}</label>
    ${e ? `<p class="err" role="alert">${esc(e.message)}</p>` : ""}
    ${inputHtml}
  </div>`;
}

function inp(name, value, extra) {
  return `<input id="f-${name}" name="${name}" value="${esc(value)}" ${extra || ""}>`;
}

/** Errors that belong to a group (founders, owners, use of funds) and not one box. */
function groupError(name) {
  const e = form.errors.find(x => x.field === name);
  return e ? `<p class="err" role="alert">${esc(e.message)}</p>` : "";
}

function numOrBlank(n) {
  return (n === undefined || n === null || n === 0) ? "" : n;
}

function drawForm() {
  const c = form.c;
  const card = c.card;
  const names = state.legal.stepNames;
  const steps = names.map((n, i) => `
    <button class="${form.step === i + 1 ? "on" : ""}" onclick="goStep(${i + 1})"><span class="n">${i + 1}</span>${esc(n)}</button>`).join("");

  let body = "";
  if (form.step === 1) body = stepFounders(c);
  else if (form.step === 2) body = stepCompany(c);
  else if (form.step === 3) body = stepPitch(c);
  else if (form.step === 4) body = stepMoney(c);
  else body = stepRisks(c);

  app().innerHTML = `
    <button class="link" onclick="renderFounder()">&larr; My campaigns</button>
    <div class="head" style="margin-top:8px">
      <div><h1>Listing application</h1><p class="muted">${esc(card.id)} · ${esc(card.company || "New campaign")} · saved as a draft</p></div>
    </div>
    ${card.rejectReason ? `<div class="notice red" style="margin-bottom:16px"><b>Fix before resubmitting:</b> ${esc(card.rejectReason)}</div>` : ""}
    <div class="split">
      <div>
        <div class="steps">${steps}</div>
        <form class="card" id="step-form" onsubmit="return false">
          ${form.errors.length > 0 ? `<div class="notice red" style="margin-bottom:6px">Please fix the ${form.errors.length} highlighted ${form.errors.length === 1 ? "field" : "fields"} below.</div>` : ""}
          ${body}
          <div class="formnav">
            ${form.step > 1 ? `<button type="button" onclick="goStep(${form.step - 1})">Back</button>` : ""}
            <button type="button" onclick="saveDraft()">Save draft</button>
            <span class="spacer"></span>
            ${form.step < 5 ? `<button type="button" class="primary" onclick="nextStep()">Next</button>`
                            : `<button type="button" class="primary" onclick="submitApplication()">Submit for review</button>`}
          </div>
        </form>
      </div>
      <div class="sticky">
        <div class="aibox" id="pitch-box">
          <h3>Pitch Coach (AI)</h3>
          <p class="small muted" style="margin:6px 0 12px">Get a score and 3 tips on your pitch. Your form is saved first.</p>
          <button type="button" class="ai" onclick="pitchCoach()">Get AI feedback</button>
        </div>
      </div>
    </div>`;
  wireFormExtras();
}

// ---------- Step 1: Founders ----------
function stepFounders(c) {
  let rows = "";
  const count = Math.max(1, c.founders.length);
  for (let i = 1; i <= 5; i++) {
    const f = c.founders[i - 1] || { name: "", role: "", link: "" };
    const hide = i > count ? "hidden" : "";
    rows += `<div class="r r3 ${hide}" data-founder-row="${i}">
      <input name="founderName${i}" aria-label="Founder ${i} full legal name" placeholder="Full legal name" value="${esc(f.name)}">
      <input name="founderRole${i}" aria-label="Founder ${i} role" placeholder="Role, e.g. CEO" value="${esc(f.role)}">
      <input name="founderLink${i}" aria-label="Founder ${i} profile link" placeholder="https://linkedin.com/in/..." value="${esc(f.link)}">
    </div>`;
  }
  const e = form.errors.find(x => x.field === "founders");
  return `
    <h2>1. Founders</h2>
    <p class="muted small">Real people with real work history. Investors see this.</p>
    <div class="field ${e ? "bad" : ""}">
      <label>Founders <span class="hint">(full legal name, role, professional profile link)</span></label>
      ${groupError("founders")}
      <div class="repeat">${rows}</div>
      <button type="button" class="link" onclick="showNextRow('founder', 5)">+ Add another founder</button>
    </div>
    ${field("pastIssues", "Has any founder had a failed company or a legal dispute?",
      `<select id="f-pastIssues" name="pastIssues"><option value="NO">No</option><option value="YES" ${c.pastIssues ? "selected" : ""}>Yes</option></select>`)}
    <div id="past-note" class="${c.pastIssues ? "" : "hidden"}">
      ${field("pastIssuesNote", "Explain what happened", `<textarea id="f-pastIssuesNote" name="pastIssuesNote">${esc(c.pastIssuesNote)}</textarea>`, "(honest disclosure is shown to investors)")}
    </div>`;
}

// ---------- Step 2: Company ----------
function stepCompany(c) {
  const card = c.card;
  const sectors = state.legal.sectors.map(s => `<option ${card.sector === s ? "selected" : ""}>${esc(s)}</option>`).join("");
  return `
    <h2>2. Company</h2>
    <div class="two">
      ${field("company", "Registered company name", inp("company", card.company))}
      ${field("regNo", "Registration number", inp("regNo", c.regNo), "(from the official registry)")}
      ${field("country", "Country of registration", inp("country", c.country))}
      ${field("regDate", "Date of registration", inp("regDate", c.regDate, 'type="date"'))}
    </div>
    ${field("website", "Website", inp("website", c.website, 'placeholder="https://"'))}
    <div class="two">
      ${field("sector", "Sector", `<select id="f-sector" name="sector"><option value="">Choose...</option>${sectors}</select>`)}
      ${field("stage", "Stage", `<select id="f-stage" name="stage">
          <option value="PROTOTYPE" ${card.stage === "PROTOTYPE" ? "selected" : ""}>Prototype</option>
          <option value="REVENUE" ${card.stage === "REVENUE" ? "selected" : ""}>Earning revenue</option></select>`,
          "(there is no idea stage: you need at least a prototype)")}
    </div>`;
}

// ---------- Step 3: Pitch and traction ----------
function stepPitch(c) {
  const card = c.card;
  const revenue = card.stage === "REVENUE" ? `
    <p class="section-title">Revenue (earning-revenue companies)</p>
    <div class="three">
      ${field("rev1", "Revenue 3 months ago", inp("rev1", numOrBlank(c.revenue[0]), 'inputmode="decimal"'))}
      ${field("rev2", "Revenue 2 months ago", inp("rev2", numOrBlank(c.revenue[1]), 'inputmode="decimal"'))}
      ${field("rev3", "Revenue last month", inp("rev3", numOrBlank(c.revenue[2]), 'inputmode="decimal"'))}
    </div>
    ${field("evidenceLink", "Evidence link", inp("evidenceLink", c.evidenceLink, 'placeholder="https:// (statement, dashboard)"'))}`
    : `<div class="notice blue small" style="margin-top:14px">Revenue questions appear if you choose <b>Earning revenue</b> in step 2.</div>`;
  return `
    <h2>3. Pitch and traction</h2>
    ${field("tagline", "Tagline", inp("tagline", card.tagline, 'maxlength="100"'), "(10 to 100 characters)")}
    ${field("problem", "Problem and solution", `<textarea id="f-problem" name="problem" style="min-height:140px">${esc(c.problem)}</textarea>`, "(at least 150 characters)")}
    <p class="small muted" id="problem-count"></p>
    <div class="two">
      ${field("productLink", "Product link", inp("productLink", c.productLink, 'placeholder="https:// app, site or demo video"'))}
      ${field("customers", "Number of customers or users", inp("customers", c.customers, 'inputmode="numeric"'))}
    </div>
    ${revenue}`;
}

// ---------- Step 4: Money and deal ----------
function stepMoney(c) {
  const card = c.card;
  const isRevenue = card.stage === "REVENUE";
  let owners = "";
  const ownerCount = Math.max(2, c.owners.length);
  for (let i = 1; i <= 10; i++) {
    const o = c.owners[i - 1] || { name: "", percent: "" };
    owners += `<div class="r r2 ${i > ownerCount ? "hidden" : ""}" data-owner-row="${i}">
      <input name="ownerName${i}" aria-label="Owner ${i} name" placeholder="Owner name" value="${esc(o.name)}">
      <input name="ownerPct${i}" aria-label="Owner ${i} percentage" placeholder="%" inputmode="decimal" value="${esc(numOrBlank(o.percent))}">
    </div>`;
  }
  let funds = "";
  const fundCount = Math.max(2, c.funds.length);
  for (let i = 1; i <= 5; i++) {
    const f = c.funds[i - 1] || { item: "", amount: "" };
    funds += `<div class="r r2 ${i > fundCount ? "hidden" : ""}" data-fund-row="${i}">
      <input name="fundItem${i}" aria-label="Use of funds item ${i}" placeholder="What the money is for" value="${esc(f.item)}">
      <input name="fundAmount${i}" aria-label="Use of funds amount ${i}" placeholder="Amount" inputmode="decimal" value="${esc(numOrBlank(f.amount))}">
    </div>`;
  }
  const t = card.type;
  const ownersBad = form.errors.find(x => x.field === "owners");
  const fundsBad = form.errors.find(x => x.field === "useOfFunds");
  return `
    <h2>4. Money and deal</h2>
    <div class="two">
      ${field("raisedBefore", "Money raised before, and from whom", inp("raisedBefore", c.raisedBefore, 'placeholder="None"'))}
      ${field("debts", "Existing debts", inp("debts", c.debts, 'placeholder="None"'))}
    </div>
    <div class="field ${ownersBad ? "bad" : ""}">
      <label>Current owners and their % <span class="hint">(must total exactly 100)</span></label>
      ${groupError("owners")}
      <div class="repeat">${owners}</div>
      <button type="button" class="link" onclick="showNextRow('owner', 10)">+ Add owner</button>
    </div>

    <p class="section-title">The deal</p>
    ${field("dealType", "Deal type", `<select id="f-dealType" name="dealType">
        <option value="EQUITY" ${t === "EQUITY" ? "selected" : ""}>Equity (investors get shares now)</option>
        <option value="SAFE" ${t === "SAFE" ? "selected" : ""}>SAFE (shares at the next funding round)</option>
        ${isRevenue ? `<option value="REVENUE_SHARE" ${t === "REVENUE_SHARE" ? "selected" : ""}>Revenue share (share of monthly revenue)</option>` : ""}
      </select>`, isRevenue ? "" : "(revenue share is only for companies earning revenue)")}
    <div class="two" id="terms-box">${termsFields(t, c)}</div>
    <div class="two">
      ${field("minTarget", "Minimum target (USD)", inp("minTarget", numOrBlank(card.minTarget), 'inputmode="decimal"'), "($1,000 to $1,000,000)")}
      ${field("maximum", "Maximum (USD)", inp("maximum", numOrBlank(card.maximum), 'inputmode="decimal"'), "(up to 3x the minimum)")}
      ${field("minInvestment", "Minimum investment (USD)", inp("minInvestment", numOrBlank(card.minInvestment), 'inputmode="decimal"'), "($10 to 10% of the minimum)")}
      ${field("durationDays", "Campaign duration (days)", inp("durationDays", numOrBlank(c.durationDays), 'inputmode="numeric"'), "(7 to 90)")}
    </div>
    <div class="field ${fundsBad ? "bad" : ""}">
      <label>Use of funds <span class="hint">(up to 5 items, must total exactly the maximum)</span></label>
      ${groupError("useOfFunds")}
      <div class="repeat">${funds}</div>
      <button type="button" class="link" onclick="showNextRow('fund', 5)">+ Add item</button>
    </div>`;
}

/** The deal-specific boxes change with the deal type (term1 and term2 in Java). */
function termsFields(type, c) {
  const sameType = c.card.type === type;
  const t1 = sameType ? numOrBlank(c.term1) : "";
  const t2 = sameType ? numOrBlank(c.term2) : "";
  if (type === "SAFE") {
    return field("term1", "Valuation cap (USD)", inp("term1", t1, 'inputmode="decimal"'), "($100,000 to $50,000,000)");
  }
  if (type === "REVENUE_SHARE") {
    return field("term1", "Share of monthly revenue for all investors (%)", inp("term1", t1, 'inputmode="decimal"'), "(1 to 10)")
         + field("term2", "Repayment multiple", inp("term2", t2, 'inputmode="decimal"'), "(1.2 to 2, e.g. 1.5 = repaid 1.5x)");
  }
  return field("term1", "Pre-money valuation (USD)", inp("term1", t1, 'inputmode="decimal"'), "($100,000 to $50,000,000)")
       + field("term2", "Existing number of shares", inp("term2", t2, 'inputmode="numeric"'));
}

// ---------- Step 5: Risks and declaration ----------
function stepRisks(c) {
  const decl = state.legal.founderDeclaration.map((text, i) => `
    <label class="check"><input type="checkbox" name="decl${i + 1}" ${c.declarationAccepted ? "checked" : ""}> ${esc(text)}</label>`).join("");
  const e = form.errors.find(x => x.field === "declaration");
  return `
    <h2>5. Risks and declaration</h2>
    <p class="muted small">Name the 3 biggest risks to your business. Honest risks build investor trust.</p>
    ${field("risk1", "Risk 1", `<textarea id="f-risk1" name="risk1" style="min-height:60px">${esc(c.risks[0])}</textarea>`)}
    ${field("risk2", "Risk 2", `<textarea id="f-risk2" name="risk2" style="min-height:60px">${esc(c.risks[1])}</textarea>`)}
    ${field("risk3", "Risk 3", `<textarea id="f-risk3" name="risk3" style="min-height:60px">${esc(c.risks[2])}</textarea>`)}
    <p class="section-title">Founder declaration (every box required)</p>
    <div class="field ${e ? "bad" : ""}">${groupError("declaration")}<div class="box" style="border:1px solid var(--line);border-radius:10px;padding:4px 12px">${decl}</div></div>
    <p class="small muted" style="margin-top:8px">FundBridge is a student project and does not handle real money. A real platform would need these texts written by a lawyer.</p>`;
}

function showNextRow(kind, max) {
  for (let i = 1; i <= max; i++) {
    const row = document.querySelector(`[data-${kind}-row="${i}"]`);
    if (row && row.classList.contains("hidden")) { row.classList.remove("hidden"); return; }
  }
  toast("That is the most this form allows.");
}

function wireFormExtras() {
  const past = $("f-pastIssues");
  if (past) past.onchange = () => $("past-note").classList.toggle("hidden", past.value !== "YES");
  const deal = $("f-dealType");
  if (deal) deal.onchange = () => { $("terms-box").innerHTML = termsFields(deal.value, form.c); };
  const problem = $("f-problem");
  if (problem) {
    const update = () => { $("problem-count").textContent = problem.value.length + " characters (at least 150)"; };
    problem.oninput = update;
    update();
  }
}

/** Every box on the current step, as name -> value (tick boxes send true or false). */
function collectStep() {
  const data = { id: form.id, step: form.step };
  document.querySelectorAll("#step-form [name]").forEach(el => {
    data[el.name] = el.type === "checkbox" ? el.checked : el.value;
  });
  return data;
}

/** Saves the step in Java and returns its reply ({valid, fields, campaign}). */
async function saveCurrentStep() {
  const r = await api("saveStep", collectStep());
  if (!r.ok) { showError(r); return null; }
  form.c = r.campaign;
  return r;
}

async function saveDraft() {
  const r = await saveCurrentStep();
  if (!r) return;
  form.errors = [];
  drawForm();
  toast("Draft saved.");
}

async function nextStep() {
  const r = await saveCurrentStep();
  if (!r) return;
  form.errors = r.fields;
  if (r.valid) {
    form.step++;
    form.errors = [];
  }
  drawForm();
  window.scrollTo(0, 0);
}

/** Clicking a step or Back saves what is typed (even if not valid yet) and moves. */
async function goStep(step) {
  const r = await saveCurrentStep();
  if (!r) return;
  form.step = step;
  form.errors = [];
  drawForm();
  window.scrollTo(0, 0);
}

async function submitApplication() {
  const saved = await saveCurrentStep();
  if (!saved) return;
  const r = await api("submit", { id: form.id });
  if (r.ok) {
    toast(r.message);
    return renderFounder();
  }
  if (r.step) {   // Java says which step has a problem: jump there and show every field error
    form.step = r.step;
    form.errors = r.fields || [];
    drawForm();
    window.scrollTo(0, 0);
  }
  showError(r);
}

async function pitchCoach() {
  const saved = await saveCurrentStep();
  if (!saved) return;
  runAI("pitch-box", "pitchCoach", { id: form.id }, "Pitch Coach (AI)");
}

// =====================================================================
//  Admin
// =====================================================================

let adminCache = null;

async function renderAdmin(tab) {
  state.view = "admin";
  await refreshLegal();
  renderHeader();
  const r = await api("adminData", {});
  if (!r.ok) return showError(r);
  adminCache = r;
  const pending = r.campaigns.filter(c => c.status === "PENDING");
  const openReports = r.reports.filter(x => x.campaignStatus === "LIVE" || x.campaignStatus === "PAUSED");
  const tabs = [
    ["queue", "Review queue", pending.length],
    ["campaigns", "All campaigns", 0],
    ["users", "Users", 0],
    ["reports", "Investor reports", openReports.length],
  ].map(([key, label, n]) => `<button class="${tab === key ? "on" : ""}" onclick="renderAdmin('${key}')">${label}${n > 0 ? `<span class="count">${n}</span>` : ""}</button>`).join("");

  let body = "";
  if (tab === "queue") body = adminQueue(pending);
  else if (tab === "campaigns") body = adminCampaigns(r.campaigns);
  else if (tab === "users") body = adminUsers(r.users);
  else body = adminReports(r.reports);

  app().innerHTML = `
    <div class="head">
      <div><h1>Admin</h1><p class="muted">Review applications, watch live campaigns and run the platform.</p></div>
      <div class="row">
        <label for="adv-days" class="small" style="margin:0">Advance platform date by</label>
        <input id="adv-days" value="7" inputmode="numeric" style="width:70px">
        <span class="small">days</span>
        <button class="primary" onclick="advanceDate()">Advance date</button>
        <button onclick="doAction('platformReport', {})">Save platform report</button>
      </div>
    </div>
    <div class="tabs">${tabs}</div>
    ${body}`;
}

function adminQueue(pending) {
  if (pending.length === 0) return `<div class="card"><p>No applications are waiting for review.</p></div>`;
  return `<div class="grid">${pending.map(card => campaignCard(card,
    `<p class="small muted">Founder: ${esc(card.founder)}</p>
     <button class="primary" onclick="renderReview('${esc(card.id)}')">Review application</button>`, false)).join("")}</div>`;
}

function adminCampaigns(list) {
  const rows = list.map(c => {
    let actions = `<button class="small" onclick="renderCampaign('${esc(c.id)}')">View</button>`;
    if (c.status === "PENDING") actions = `<button class="small primary" onclick="renderReview('${esc(c.id)}')">Review</button>`;
    if (c.status === "LIVE" || c.status === "CLOSING") actions += ` <button class="small" onclick="pauseDialog('${esc(c.id)}')">Pause</button>`;
    if (c.status === "PAUSED") actions += ` <button class="small" onclick="doAction('resume', {id:'${esc(c.id)}'}, () => renderAdmin('campaigns'))">Resume</button>`;
    if (c.status === "LIVE" || c.status === "PAUSED" || c.status === "CLOSING") actions += ` <button class="small danger" onclick="removeDialog('${esc(c.id)}')">Remove</button>`;
    if (c.status === "FUNDED") actions += ` <button class="small" onclick="exitDialog('${esc(c.id)}', '${esc(c.company)}')">Record exit</button>`;
    if (c.status === "DRAFT") actions = `<span class="small muted">draft</span>`;
    return `<tr>
      <td>${esc(c.id)}</td>
      <td><b>${esc(c.company || "Untitled draft")}</b><br><span class="small muted">${esc(c.founder)}${c.adminNote ? " · " + esc(c.adminNote) : ""}</span></td>
      <td>${pill(c.status)}</td><td>${esc(typeLabel(c.type))}</td>
      <td class="num">${money0(c.raised)}<br><span class="small muted">of ${money0(c.minTarget)}</span></td>
      <td class="num">${c.reportCount > 0 ? pill(c.reportCount + " reports", "REJECT") : "0"}</td>
      <td><div class="row">${actions}</div></td></tr>`;
  }).join("");
  return `<div class="card tablewrap"><table>
    <thead><tr><th>ID</th><th>Company</th><th>Status</th><th>Type</th><th class="num">Raised</th><th class="num">Reports</th><th>Actions</th></tr></thead>
    <tbody>${rows}</tbody></table></div>`;
}

function adminUsers(list) {
  const rows = list.map(u => {
    const isAdmin = u.role === "ADMIN";
    const levels = ["NONE", "IDENTITY", "BUSINESS"].map(l => `<option value="${l}" ${u.verification === l ? "selected" : ""}>${verificationLabel(l)}</option>`).join("");
    return `<tr>
      <td><b>${esc(u.username)}</b><br><span class="small muted">${esc(u.fullName)}</span></td>
      <td>${esc(u.role === "INVESTOR" ? u.investorType : u.role.charAt(0) + u.role.slice(1).toLowerCase())}
        ${u.role === "INVESTOR" ? `<br><span class="small muted">income ${money0(u.income)}</span>` : ""}</td>
      <td>${isAdmin ? "" : `<select aria-label="Verification for ${esc(u.username)}" onchange="doAction('setVerification', {username:'${esc(u.username)}', level:this.value})">${levels}</select>`}</td>
      <td>${u.active ? pill("ACTIVE", "LIVE") : pill("SUSPENDED")}</td>
      <td>${isAdmin ? "" : (u.active
        ? `<button class="small danger" onclick="doAction('setActive', {username:'${esc(u.username)}', active:false}, () => renderAdmin('users'))">Suspend</button>`
        : `<button class="small" onclick="doAction('setActive', {username:'${esc(u.username)}', active:true}, () => renderAdmin('users'))">Reactivate</button>`)}</td>
    </tr>`;
  }).join("");
  return `<div class="card tablewrap"><table>
    <thead><tr><th>User</th><th>Type</th><th>Verification badge</th><th>Status</th><th></th></tr></thead>
    <tbody>${rows}</tbody></table></div>`;
}

function adminReports(list) {
  if (list.length === 0) return `<div class="card"><p>No investor reports yet.</p></div>`;
  const rows = list.map(x => `<tr>
    <td>${esc(x.date)}</td>
    <td><b>${esc(x.company)}</b> (${esc(x.campaignId)})<br>${pill(x.campaignStatus)}</td>
    <td>${esc(x.reason)}<br><span class="small muted">by ${esc(x.reporter)}${x.invested ? " · has invested" : ""}</span></td>
    <td><div class="row">
      <button class="small" onclick="renderCampaign('${esc(x.campaignId)}')">View</button>
      ${x.campaignStatus === "LIVE" ? `<button class="small" onclick="pauseDialog('${esc(x.campaignId)}')">Pause</button>` : ""}
      ${x.campaignStatus === "PAUSED" ? `<button class="small" onclick="doAction('resume', {id:'${esc(x.campaignId)}'}, () => renderAdmin('reports'))">Resume</button>` : ""}
      ${x.campaignStatus === "LIVE" || x.campaignStatus === "PAUSED" ? `<button class="small danger" onclick="removeDialog('${esc(x.campaignId)}')">Remove</button>` : ""}
    </div></td></tr>`).join("");
  return `<div class="card tablewrap"><table>
    <thead><tr><th>Date</th><th>Campaign</th><th>Reason</th><th>Actions</th></tr></thead><tbody>${rows}</tbody></table></div>`;
}

async function advanceDate() {
  const r = await api("advanceDate", { days: $("adv-days").value });
  if (!r.ok) return showError(r);
  const list = r.changes.length > 0 ? `<ul>${r.changes.map(x => `<li>${esc(x)}</li>`).join("")}</ul>` : `<p class="muted">No deadlines were reached.</p>`;
  openModal(`<h2>Platform date is now ${esc(r.today)}</h2>${list}
    <div class="actions"><button class="primary" onclick="closeModal()">OK</button></div>`);
  renderAdmin("campaigns");
}

function pauseDialog(id) {
  openModal(`<h2>Pause ${esc(id)}</h2>
    <p class="muted">A paused campaign stops taking money while you investigate. You can resume or remove it later.</p>
    <label for="pz-note">Note (shown on the campaign page)</label><input id="pz-note" placeholder="Investigating an investor report">
    <div class="actions"><button onclick="closeModal()">Cancel</button><button class="primary" id="pz-go">Pause</button></div>`);
  $("pz-go").onclick = async () => {
    const r = await doAction("pause", { id, note: $("pz-note").value });
    if (r) { closeModal(); renderAdmin("campaigns"); }
  };
}

function removeDialog(id) {
  openModal(`<h2>Remove ${esc(id)}</h2>
    <p>The campaign is REMOVED and every ACTIVE investment is refunded. This cannot be undone.</p>
    <label for="rm-reason">Reason (saved and shown in the platform report)</label><textarea id="rm-reason"></textarea>
    <label class="check"><input type="checkbox" id="rm-fraud"> This is fraud: also suspend the founder's account.</label>
    <div class="actions"><button onclick="closeModal()">Cancel</button><button class="danger" id="rm-go">Remove and refund</button></div>`);
  $("rm-go").onclick = async () => {
    const r = await doAction("remove", { id, reason: $("rm-reason").value, fraud: $("rm-fraud").checked });
    if (r) { closeModal(); renderAdmin("campaigns"); }
  };
}

// ---------- Review screen ----------

async function renderReview(id) {
  state.view = "review";
  renderHeader();
  const r = await api("review", { id });
  if (!r.ok) return showError(r);
  const c = r.campaign;
  const card = c.card;
  const flags = r.flags.length === 0 ? `<p class="small muted">No automatic flags.</p>`
    : `<ul style="margin:0;padding-left:18px">${r.flags.map(f => `<li>${esc(f)}</li>`).join("")}</ul>`;
  const past = r.pastRejections.length === 0 ? `<p class="small muted">No past rejections for registration number ${esc(c.regNo)}.</p>`
    : `<ul style="margin:0;padding-left:18px">${r.pastRejections.map(x => `<li class="small">${esc(x.date)} (${esc(x.campaignId)}): ${esc(x.reason)}</li>`).join("")}</ul>
       <p class="small muted">${r.recentRejections} in the last 6 months (3 blocks new applications).</p>`;
  const checks = state.legal.checklist.map((text, i) => `
    <label class="check"><input type="checkbox" class="chk" id="chk${i}" ${c.checklist[i] === "true" || c.checklist[i] === true ? "checked" : ""}> ${esc(text)}</label>`).join("");
  const failOptions = state.legal.checklist.map((text, i) => `<option value="${i}">${esc(text)}</option>`).join("");

  app().innerHTML = `
    <button class="link" onclick="renderAdmin('queue')">&larr; Review queue</button>
    <div class="head" style="margin-top:8px">
      <div><h1>Review: ${esc(card.company)}</h1><p class="muted">${esc(card.tagline)}</p></div>
      <div class="row">${pill(card.status)} ${pill(typeLabel(card.type), "type")} <span class="small muted">${esc(card.id)} · founder ${esc(card.founder)} · submitted ${esc(c.submittedDate)}</span></div>
    </div>
    <div class="split">
      <div class="card">${applicationView(c)}</div>
      <div class="stack">
        <div class="card"><h3>Automatic flags (Java)</h3><div style="margin-top:8px">${flags}</div></div>
        <div class="card"><h3>Past rejections</h3><div style="margin-top:8px">${past}</div></div>
        <div class="aibox" id="review-ai"></div>
        <div class="card checklist">
          <h3>Verification checklist</h3>
          <p class="small muted" style="margin:4px 0 8px">Approve unlocks only when all 7 are ticked.</p>
          ${checks}
          <div class="row" style="margin-top:14px">
            <button class="primary" id="approve-btn" ${card.status === "PENDING" ? "" : "disabled"}>Approve</button>
          </div>
          <hr>
          <h3>Reject</h3>
          <label for="rej-item">Which item failed?</label>
          <select id="rej-item">${failOptions}</select>
          <label for="rej-reason">Reason for the founder</label>
          <textarea id="rej-reason" placeholder="Be specific so the founder can fix it"></textarea>
          <button class="danger" id="reject-btn" style="margin-top:10px" ${card.status === "PENDING" ? "" : "disabled"}>Reject with reason</button>
        </div>
      </div>
    </div>`;

  // The button is locked until all 7 boxes are ticked (Java checks again when it is pressed)
  const updateApprove = () => {
    const all = Array.from(document.querySelectorAll(".chk")).every(b => b.checked);
    $("approve-btn").disabled = !all || card.status !== "PENDING";
  };
  document.querySelectorAll(".chk").forEach(b => b.onchange = updateApprove);
  updateApprove();

  const ticks = () => {
    const data = { id };
    document.querySelectorAll(".chk").forEach((b, i) => { data["check" + i] = b.checked; });
    return data;
  };
  $("approve-btn").onclick = async () => {
    const r2 = await doAction("approve", ticks());
    if (r2) renderAdmin("queue");
  };
  $("reject-btn").onclick = async () => {
    const data = ticks();
    data.failedItem = $("rej-item").value;
    data.reason = $("rej-reason").value;
    const r2 = await doAction("reject", data);
    if (r2) renderAdmin("queue");
  };

  if (card.status === "PENDING") runAI("review-ai", "reviewAssistant", { id }, "AI Review Assistant");
  else $("review-ai").innerHTML = `<h3>AI Review Assistant</h3><p class="small muted">Only runs on pending applications.</p>`;
}

// =====================================================================
//  Browse (home page for investors and founders)
// =====================================================================

const browse = { search: "", sector: "All" };

async function renderBrowse() {
  state.view = "browse";
  renderHeader();
  const sectors = ["All"].concat(state.legal.sectors)
    .map(s => `<option ${browse.sector === s ? "selected" : ""}>${esc(s)}</option>`).join("");
  const isInvestor = state.user.role === "INVESTOR";
  app().innerHTML = `
    <div class="head">
      <div>
        <h1>Live campaigns</h1>
        <p class="muted">${isInvestor
          ? "Read the AI due diligence report, then invest within your limits. All-or-nothing: if a campaign misses its minimum, you are refunded."
          : "See what other founders are raising, read-only. Your own campaigns are under My campaigns."}</p>
      </div>
      <div id="avail" class="chip-dark"></div>
    </div>
    <form class="row" id="search-form" style="margin-bottom:20px" onsubmit="return false">
      <label for="s-text" class="hidden">Search</label>
      <input id="s-text" placeholder="Search by company, tagline or ID (e.g. C002)" value="${esc(browse.search)}" style="max-width:360px">
      <label for="s-sector" class="small" style="margin:0">Sector</label>
      <select id="s-sector" style="max-width:220px">${sectors}</select>
      <button type="submit" class="primary">Search</button>
    </form>
    ${isInvestor ? copilotPanel() : ""}
    <div id="id-match"></div>
    <div id="results"><p class="muted">Loading...</p></div>
    <div id="for-sale"></div>`;
  $("search-form").onsubmit = () => {
    browse.search = $("s-text").value;
    browse.sector = $("s-sector").value;
    loadListings();
    return false;
  };
  $("s-sector").onchange = () => { browse.sector = $("s-sector").value; loadListings(); };
  if ($("cp-form")) $("cp-form").onsubmit = () => { askCopilot(); return false; };
  loadListings();
}

async function loadListings() {
  const r = await api("listings", { search: browse.search, sector: browse.sector });
  if (!r.ok) return showError(r);
  if (r.available !== undefined && $("avail")) {
    $("avail").innerHTML = `<span class="small muted">Available in your wallet</span><br><b class="bignum" style="font-size:22px">${money(r.available)}</b>`;
  }
  const isInvestor = state.user.role === "INVESTOR";
  // Typed an ID of a funded/exited company: show it on its own, since it is not a live campaign
  $("id-match").innerHTML = r.idMatch
    ? `<h2 style="margin:0 0 10px">Campaign ${esc(r.idMatch.id)}</h2>
       <p class="small muted">This campaign is no longer raising money, so it is not in the live list. Open it to see its updates${r.idMatch.type === "EQUITY" ? " and secondary market" : ""}.</p>
       <div class="grid" style="margin-bottom:24px">${campaignCard(r.idMatch, "", true)}</div>`
    : "";
  $("results").innerHTML = r.campaigns.length === 0
    ? (r.idMatch ? "" : `<div class="card"><p>No live campaigns match your search.</p></div>`)
    : `<div class="grid">${r.campaigns.map(card => campaignCard(card, "", true)).join("")}</div>`;
  $("for-sale").innerHTML = sharesForSaleHtml(r.forSale || [], isInvestor);
}

// "Shares for sale" table: funded companies whose investors are selling shares
function sharesForSaleHtml(rows, isInvestor) {
  const intro = isInvestor
    ? "Funded companies where other investors are selling shares. Open a company to buy. You need money in your wallet, and the same yearly limit applies."
    : "Funded companies where investors are selling shares to each other. Founders can look but not buy.";
  const body = rows.length === 0
    ? `<div class="card"><p class="muted">No shares are for sale right now${browse.search || (browse.sector && browse.sector !== "All") ? " that match your search" : ""}.</p></div>`
    : `<div class="card tablewrap"><table>
        <thead><tr><th>Company</th><th>Sector</th><th>Shares for sale</th><th>Lowest price</th><th>Last price</th><th>Campaign price</th><th></th></tr></thead>
        <tbody>${rows.map(x => `<tr>
          <td><b>${esc(x.company)}</b><br><span class="small muted">${esc(x.id)} · ${x.listings} seller listing${x.listings === 1 ? "" : "s"}</span></td>
          <td>${esc(x.sector)}</td>
          <td>${x.shares.toLocaleString()}</td>
          <td><b>${money(x.lowestPrice)}</b></td>
          <td>${money(x.lastPrice)}</td>
          <td class="muted">${money(x.campaignPrice)}</td>
          <td><button class="${isInvestor ? "primary" : ""}" onclick="openMarket('${esc(x.id)}')">${isInvestor ? "Buy shares" : "View market"}</button></td>
        </tr>`).join("")}</tbody></table></div>`;
  return `<h2 style="margin:28px 0 6px">Shares for sale</h2><p class="small muted" style="margin:0 0 12px">${intro}</p>${body}`;
}

// Open a company's page and scroll to its secondary market
async function openMarket(id) {
  await renderCampaign(id);
  const tryScroll = (n) => {
    const box = $("market-box");
    if (box && box.innerHTML.trim()) box.scrollIntoView({ behavior: "smooth", block: "start" });
    else if (n > 0) setTimeout(() => tryScroll(n - 1), 150);
  };
  tryScroll(15);
}

// Old name kept so earlier calls still work
function renderInvestor() { return renderBrowse(); }

// =====================================================================
//  Campaign page: the investor's parts
// =====================================================================

function renderCampaignInvestor(c, r) {
  const card = c.card;
  const id = card.id;
  const canInvest = card.status === "LIVE" && !card.full;
  let html = "";
  if (r.myInvestment > 0) {
    html += `<div class="notice green small">You have ${money(r.myInvestment)} in this campaign. See your Wallet for details.</div>`;
  }
  html += `<p class="small muted">Available in your wallet: <b>${money(r.available)}</b></p>
    <div class="row">
      <button class="primary" ${canInvest ? "" : "disabled"} onclick="openInvest('${esc(id)}')">Invest</button>
      ${card.status === "LIVE" ? `<button class="danger" ${r.alreadyReported ? "disabled" : ""} onclick="openReport('${esc(id)}')">${r.alreadyReported ? "Reported" : "Report"}</button>` : ""}
    </div>
    ${canInvest ? "" : `<p class="small muted">${card.full ? "This campaign has reached its maximum." : `This campaign is ${esc(card.status)} and does not accept money.`}</p>`}`;
  $("side-actions").innerHTML = html;

  $("ai-panels").innerHTML = `
    <div class="aibox" id="dd-box" style="margin-top:16px"></div>
    <div class="aibox" style="margin-top:16px">
      <h3>Ask the AI about this campaign</h3>
      <p class="small muted" style="margin:4px 0 10px">Answers use only this campaign's information. Amounts are calculated by FundBridge, not the AI. The AI never tells you whether to invest.</p>
      <div id="chat-log" class="stack"></div>
      <form class="row" id="ask-form" style="margin-top:10px" onsubmit="return false">
        <label for="ask-q" class="hidden">Your question</label>
        <input id="ask-q" placeholder="e.g. What happens to my $500 if they miss the minimum?" maxlength="300">
        <button type="submit" class="ai">Ask</button>
      </form>
    </div>`;
  $("ask-form").onsubmit = () => { askQuestion(id); return false; };
  runAI("dd-box", "dueDiligence", { id }, "AI due diligence report");
}

async function askQuestion(id) {
  const q = $("ask-q").value.trim();
  if (!q) return;
  const n = document.querySelectorAll("#chat-log .q").length;
  const boxId = "answer-" + n;
  $("chat-log").insertAdjacentHTML("beforeend", `
    <div class="q"><p class="small"><b>You:</b> ${esc(q)}</p><div id="${boxId}" class="small" style="margin-top:4px"></div></div>`);
  $("ask-q").value = "";
  const box = $(boxId);
  box.innerHTML = `<span class="spin"></span>Analysing...`;
  const r = await api("askAI", { id, question: q });
  if (!$(boxId)) return;
  if (!r.ok) {
    box.innerHTML = `<span class="exception-name">${esc(r.exception)} caught</span> ${esc(r.error)}`;
    return;
  }
  box.innerHTML = `<p class="raw">${esc(r.raw)}</p><p class="disclaimer">${esc(r.disclaimer)}</p>`;
}

// ---------- Invest dialog ----------

function openInvest(id) {
  openModal(`
    <h2>Invest</h2>
    <p class="muted small">Type an amount and press Calculate. FundBridge (Java) works out exactly what you get.</p>
    <label for="inv-amount">Amount (USD)</label>
    <div class="row"><input id="inv-amount" inputmode="decimal" style="flex:1"><button id="inv-calc">Calculate</button></div>
    <div id="inv-error"></div>
    <div id="inv-quote" class="hidden" style="margin-top:12px">
      <div class="quote-card" id="inv-quote-text"></div>
      <div class="aibox" id="explain-box" style="margin-top:12px">
        <h3>Explain This Deal (AI)</h3>
        <p class="small muted" style="margin:4px 0 10px">A plain-English explanation using only the numbers above.</p>
        <button class="ai" id="inv-explain">Explain this deal</button>
      </div>
      <label class="check" style="margin-top:14px"><input type="checkbox" id="inv-risk"> ${esc(state.legal.riskAcknowledgement)}</label>
    </div>
    <div class="actions">
      <button onclick="closeModal()">Cancel</button>
      <button class="primary" id="inv-confirm">Confirm investment</button>
    </div>`);

  const showInlineError = (r) => {
    $("inv-error").innerHTML = `<div style="margin-top:10px"><span class="exception-name">${esc(r.exception)} caught</span><p class="msg">${esc(r.error)}</p></div>`;
  };

  $("inv-calc").onclick = async () => {
    $("inv-error").innerHTML = "";
    const r = await api("quote", { id, amount: $("inv-amount").value });
    if (!r.ok) { $("inv-quote").classList.add("hidden"); return showInlineError(r); }
    // Java's quote is "Label: value" lines: show them as a summary card
    $("inv-quote-text").innerHTML = r.quote.split("\n").map(line => {
      const at = line.indexOf(": ");
      return at > 0 ? `<div class="qrow"><span>${esc(line.slice(0, at))}</span><b>${esc(line.slice(at + 2))}</b></div>` : `<p class="small muted">${esc(line)}</p>`;
    }).join("") + (r.safe ? safeScenarioHtml(r.safe) : "");
    $("inv-quote").classList.remove("hidden");
    $("explain-box").innerHTML = `<h3>Explain This Deal (AI)</h3>
      <p class="small muted" style="margin:4px 0 10px">A plain-English explanation using only the numbers above.</p>
      <button class="ai" id="inv-explain">Explain this deal</button>`;
    $("inv-explain").onclick = () => runAI("explain-box", "explainDeal", { id, amount: $("inv-amount").value }, "Explain This Deal (AI)");
  };

  $("inv-confirm").onclick = async () => {
    $("inv-error").innerHTML = "";
    const risk = $("inv-risk") ? $("inv-risk").checked : false;
    const r = await api("invest", { id, amount: $("inv-amount").value, risk });
    if (!r.ok) return showInlineError(r);
    closeModal();
    openModal(`<h2>Investment made</h2><p>${esc(r.message)}</p>
      <div class="actions"><button onclick="closeModal(); renderCampaign('${esc(id)}')">Back to campaign</button>
      <button class="primary" onclick="closeModal(); renderWallet()">Open my wallet</button></div>`);
  };
}

// ---------- Report a campaign ----------

function openReport(id) {
  const reasons = state.legal.reportReasons.map(x => `<option>${esc(x)}</option>`).join("");
  openModal(`
    <h2>Report this campaign</h2>
    <p class="muted small">Your report goes to the FundBridge admin, who decides whether to pause or remove it. You can report a campaign once.</p>
    <label for="rp-reason">Reason</label><select id="rp-reason">${reasons}</select>
    <label for="rp-note">What did you notice?</label><textarea id="rp-note"></textarea>
    <div id="rp-error"></div>
    <div class="actions"><button onclick="closeModal()">Cancel</button><button class="danger" id="rp-go">Send report</button></div>`);
  $("rp-go").onclick = async () => {
    const r = await api("reportCampaign", { id, reason: $("rp-reason").value, note: $("rp-note").value });
    if (!r.ok) {
      $("rp-error").innerHTML = `<div style="margin-top:10px"><span class="exception-name">${esc(r.exception)} caught</span><p class="msg">${esc(r.error)}</p></div>`;
      return;
    }
    closeModal();
    toast(r.message);
    renderCampaign(id);
  };
}

// =====================================================================
//  Wallet
// =====================================================================

// =====================================================================
//  Charts (simple SVG drawn from numbers Java already calculated)
// =====================================================================

/** Vertical bars, e.g. 3 months of revenue. */
function barChart(values, labels) {
  const max = Math.max.apply(null, values.concat([1]));
  const w = 320, h = 130, gap = 18, bw = (w - gap * (values.length + 1)) / values.length;
  let bars = "";
  values.forEach((v, i) => {
    const bh = Math.max(2, v / max * (h - 40));
    const x = gap + i * (bw + gap), y = h - 22 - bh;
    bars += `<rect x="${x}" y="${y}" width="${bw}" height="${bh}" rx="4" fill="var(--accent)"></rect>
      <text x="${x + bw / 2}" y="${y - 5}" text-anchor="middle" font-size="11" fill="var(--ink)">${money0(v)}</text>
      <text x="${x + bw / 2}" y="${h - 6}" text-anchor="middle" font-size="10" fill="var(--muted)">${esc(labels[i])}</text>`;
  });
  return `<svg viewBox="0 0 ${w} ${h}" class="chart" role="img" aria-label="Revenue for the last 3 months">${bars}</svg>`;
}

/** A line through trade prices over time, with the campaign price as a dashed line. */
function lineChart(points, basePrice) {
  const w = 520, h = 170, pad = 34;
  const prices = points.map(p => p.price).concat([basePrice]);
  const lo = Math.min.apply(null, prices) * 0.9, hi = Math.max.apply(null, prices) * 1.1;
  const x = i => pad + (points.length === 1 ? (w - 2 * pad) / 2 : i * (w - 2 * pad) / (points.length - 1));
  const y = v => h - pad - (v - lo) / (hi - lo || 1) * (h - 2 * pad);
  const path = points.map((p, i) => (i === 0 ? "M" : "L") + x(i).toFixed(1) + " " + y(p.price).toFixed(1)).join(" ");
  const dots = points.map((p, i) => `<circle cx="${x(i)}" cy="${y(p.price)}" r="4" fill="var(--accent)"><title>${esc(p.date)}: ${p.shares} shares at ${money(p.price)}</title></circle>`).join("");
  return `<svg viewBox="0 0 ${w} ${h}" class="chart" role="img" aria-label="Share price history">
    <line x1="${pad}" x2="${w - pad}" y1="${y(basePrice)}" y2="${y(basePrice)}" stroke="var(--muted)" stroke-dasharray="4 4"></line>
    <text x="${w - pad}" y="${y(basePrice) - 6}" text-anchor="end" font-size="11" fill="var(--muted)">campaign price ${money(basePrice)}</text>
    <path d="${path}" fill="none" stroke="var(--accent)" stroke-width="2.5"></path>${dots}
    <text x="${pad}" y="${h - 8}" font-size="10" fill="var(--muted)">${esc(points[0].date)}</text>
    <text x="${w - pad}" y="${h - 8}" text-anchor="end" font-size="10" fill="var(--muted)">${esc(points[points.length - 1].date)}</text>
  </svg>`;
}

/** Horizontal share-of-total bars for the portfolio breakdowns. */
function breakdownBars(items, labelFn) {
  const total = items.reduce((t, x) => t + x.value, 0);
  if (total <= 0) return `<p class="small muted">Nothing invested yet.</p>`;
  const colors = ["#0b7a5a", "#1d4ed8", "#8f5200", "#6d28d9", "#b42318", "#0e7490", "#4d7c0f"];
  return items.filter(x => x.value > 0).map((x, i) => {
    const pct = x.value / total * 100;
    return `<div class="bd-row">
      <div class="row small" style="justify-content:space-between"><span>${esc(labelFn(x.name))}</span><span><b>${money0(x.value)}</b> · ${pct.toFixed(1)}%</span></div>
      <div class="progress" style="margin:4px 0 10px"><div class="fill" style="width:${pct}%;background:${colors[i % colors.length]}"></div></div>
    </div>`;
  }).join("");
}

function gainText(v, pct) {
  const cls = v > 0.004 ? "gain" : (v < -0.004 ? "loss" : "");
  const sign = v > 0.004 ? "+" : (v < -0.004 ? "−" : "");
  return `<span class="${cls}">${sign}${money(Math.abs(v))}${pct !== undefined ? ` (${sign}${Math.abs(pct).toFixed(1)}%)` : ""}</span>`;
}

// =====================================================================
//  Founder track record (on every campaign page)
// =====================================================================

function trackRecordHtml(list, c) {
  const name = c.founders.length > 0 ? c.founders[0].name : "This founder";
  const body = list.length === 0
    ? `<p class="small muted">This is ${esc(name)}'s first campaign on FundBridge.</p>`
    : `<table class="small"><tbody>${list.map(x => `<tr>
        <td><button class="link" onclick="renderCampaign('${esc(x.id)}')">${esc(x.company)}</button> <span class="muted">${esc(x.year)}</span></td>
        <td>${pill(x.status)}</td><td class="num">${money0(x.raised)} of ${money0(x.minTarget)}</td></tr>`).join("")}</tbody></table>`;
  return `<div class="card"><h3>Founder track record</h3><p class="small muted" style="margin:4px 0 10px">Other campaigns by the same founder and how they ended.</p>${body}</div>`;
}

// =====================================================================
//  Secondary market (equity campaigns after funding)
// =====================================================================

function renderMarket(card, m) {
  const isInvestor = state.user.role === "INVESTOR";
  let status;
  if (card.status === "EXITED") {
    status = `<div class="notice green small">The company was sold, so trading has closed. Final price: <b>${money(m.exitPrice)}</b> per share.</div>`;
  } else if (!m.tradeable) {
    status = `<div class="notice amber small">Shares are locked until <b>${esc(m.unlockDate)}</b> (30 days after funding), like StartEngine's lock-up period. Trading opens then.</div>`;
  } else {
    status = `<div class="notice blue small">Trading is open. Prices between ${money(m.minPrice)} and ${money(m.maxPrice)} per share.</div>`;
  }
  // the line starts at the campaign price on the funding date, then follows each trade
  const points = [{ date: card.fundedDate || "funding", price: m.campaignPrice, shares: 0 }].concat(m.trades);
  const chart = m.trades.length > 0 ? lineChart(points, m.campaignPrice) : `<p class="small muted">No trades yet. The campaign price was ${money(m.campaignPrice)} per share.</p>`;
  const rows = m.listings.length === 0 ? `<p class="small muted">No shares are for sale right now.</p>` : `
    <div class="tablewrap"><table class="small"><thead><tr><th>Listed</th><th class="num">Shares</th><th class="num">Price</th><th class="num">Total</th><th></th></tr></thead>
    <tbody>${m.listings.map(l => `<tr><td>${esc(l.date)}${l.mine ? " · yours" : ""}</td><td class="num">${l.remaining.toLocaleString("en-US")}</td>
      <td class="num">${money(l.price)}</td><td class="num">${money(l.total)}</td>
      <td>${isInvestor && !l.mine && m.tradeable ? `<button class="small primary" onclick="buyDialog('${esc(l.id)}', ${l.remaining}, ${l.price}, '${esc(card.id)}')">Buy</button>` : ""}
          ${l.mine ? `<button class="small" onclick="cancelListing('${esc(l.id)}', '${esc(card.id)}')">Cancel</button>` : ""}</td></tr>`).join("")}</tbody></table></div>`;
  const sell = isInvestor && m.myShares > 0 && m.tradeable
    ? `<div class="row" style="margin-top:12px"><span class="small">You own <b>${m.myShares.toLocaleString("en-US")}</b> shares (${m.myListed.toLocaleString("en-US")} listed).</span>
         <button class="small" onclick="sellDialog('${esc(card.id)}', ${m.myShares - m.myListed}, ${m.lastPrice})">Sell shares</button></div>` : "";
  $("market-box").innerHTML = `
    <div class="card">
      <div class="row" style="justify-content:space-between"><h3>Secondary market</h3>
        <span class="small muted">Last price <b style="color:var(--ink)">${money(m.lastPrice)}</b> per share</span></div>
      <p class="small muted" style="margin:4px 0 10px">Investors can sell their shares to other investors after funding. Buyers pass the same limits as a normal investment.</p>
      ${status}
      <div style="margin:12px 0">${chart}</div>
      ${rows}
      ${sell}
    </div>`;
}

/** SAFE scenarios from Java: intro line, 5-column table, dilution note. */
function safeScenarioHtml(safe) {
  const head = safe.headings.map((h, i) => `<th class="${i > 0 ? "num" : ""}">${esc(h)}</th>`).join("");
  const body = safe.rows.map(row => {
    const cls = row[4] === "Loss" ? "loss" : (row[4] === "Break even" ? "" : "gain");
    return `<tr>${row.map((cell, i) => `<td class="${i > 0 ? "num" : ""} ${i === 4 ? cls : ""}">${esc(cell)}</td>`).join("")}</tr>`;
  }).join("");
  return `<div class="safe-box">
    <p class="small" style="margin:10px 0">${esc(safe.intro)}</p>
    <div class="tablewrap"><table class="small"><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table></div>
    <p class="small muted" style="margin-top:6px">${esc(safe.note)}</p>
  </div>`;
}

function sellDialog(id, free, lastPrice) {
  openModal(`
    <h2>Sell shares</h2>
    <p class="muted small">List shares for other investors to buy. You can sell up to <b>${free.toLocaleString("en-US")}</b> shares. Last price: ${money(lastPrice)}.</p>
    <div class="two">
      <div><label for="sl-shares">Number of shares</label><input id="sl-shares" inputmode="numeric"></div>
      <div><label for="sl-price">Price per share (USD)</label><input id="sl-price" inputmode="decimal" value="${lastPrice}"></div>
    </div>
    <div id="sl-error"></div>
    <div class="actions"><button onclick="closeModal()">Cancel</button><button class="primary" id="sl-go">List for sale</button></div>`);
  $("sl-go").onclick = async () => {
    const r = await api("sellShares", { id, shares: $("sl-shares").value, price: $("sl-price").value });
    if (!r.ok) { $("sl-error").innerHTML = inlineError(r); return; }
    closeModal(); toast(r.message); renderCampaign(id);
  };
}

function buyDialog(listingId, remaining, price, id) {
  openModal(`
    <h2>Buy shares</h2>
    <p class="muted small">${remaining.toLocaleString("en-US")} shares available at ${money(price)} each. This counts towards your investment limits, like any investment.</p>
    <label for="by-shares">Number of shares</label><input id="by-shares" inputmode="numeric" value="${Math.min(remaining, 100)}">
    <p class="small" id="by-total" style="margin-top:8px"></p>
    <label class="check"><input type="checkbox" id="by-risk"> ${esc(state.legal.riskAcknowledgement)}</label>
    <div id="by-error"></div>
    <div class="actions"><button onclick="closeModal()">Cancel</button><button class="primary" id="by-go">Buy</button></div>`);
  const update = () => { const n = parseInt($("by-shares").value, 10) || 0; $("by-total").innerHTML = `Total: <b>${money(n * price)}</b>`; };
  $("by-shares").oninput = update; update();
  $("by-go").onclick = async () => {
    if (!$("by-risk").checked) { $("by-error").innerHTML = inlineError({ exception: "Check", error: "Tick the risk acknowledgement first." }); return; }
    const r = await api("buyShares", { listingId, shares: $("by-shares").value });
    if (!r.ok) { $("by-error").innerHTML = inlineError(r); return; }
    closeModal(); toast(r.message); renderCampaign(id);
  };
}

function cancelListing(listingId, id) {
  doAction("cancelListing", { listingId }, () => (id ? renderCampaign(id) : renderWallet("market")));
}

function inlineError(r) {
  return `<div style="margin-top:10px"><span class="exception-name">${esc(r.exception)} caught</span><p class="msg">${esc(r.error)}</p></div>`;
}

// =====================================================================
//  Admin: record an exit (company sold or shut down)
// =====================================================================

function exitDialog(id, company) {
  openModal(`
    <h2>Record an exit: ${esc(company)}</h2>
    <p class="muted small">Use this when a funded company is sold (acquired) or shuts down. Java pays every holder according to their deal type:
      equity by shares owned, SAFE the larger of their money back or their value at the cap, revenue share whatever is still owed.</p>
    <label class="check"><input type="checkbox" id="ex-shut"> The company shut down (nothing is paid; holdings are written off)</label>
    <div id="ex-val-box"><label for="ex-val">Sale price: valuation of the whole company (USD)</label><input id="ex-val" inputmode="decimal" placeholder="e.g. 5000000"></div>
    <div id="ex-error"></div>
    <div class="actions"><button onclick="closeModal()">Cancel</button><button class="primary" id="ex-go">Record exit and pay holders</button></div>`);
  $("ex-shut").onchange = () => $("ex-val-box").classList.toggle("hidden", $("ex-shut").checked);
  $("ex-go").onclick = async () => {
    const r = await api("recordExit", { id, valuation: $("ex-val").value, shutDown: $("ex-shut").checked });
    if (!r.ok) { $("ex-error").innerHTML = inlineError(r); return; }
    closeModal();
    openModal(`<h2>Exit recorded</h2><p>${esc(r.message)}</p><div class="actions"><button class="primary" onclick="closeModal()">OK</button></div>`);
    renderAdmin("campaigns");
  };
}

// =====================================================================
//  Analytical wallet
// =====================================================================

async function renderWallet(tab) {
  state.view = "wallet";
  renderHeader();
  tab = tab || "holdings";
  const r = await api("wallet", {});
  if (!r.ok) return showError(r);

  let limit = "";
  if (r.yearlyLimit !== undefined) {
    const used = Math.min(100, r.yearlyLimit > 0 ? r.usedThisYear / r.yearlyLimit * 100 : 100);
    limit = `<div class="card">
      <div class="row" style="justify-content:space-between"><h3>Retail investor limit</h3>
        <span class="small muted">10% of your declared income per 12 months</span></div>
      <div class="progress" style="margin-top:12px"><div class="fill" style="width:${used}%;${used >= 90 ? "background:var(--red)" : ""}"></div></div>
      <p class="small muted">${money(r.usedThisYear)} used of ${money(r.yearlyLimit)} · ${money(Math.max(0, r.yearlyLimit - r.usedThisYear))} left</p>
    </div>`;
  }

  let body;
  if (tab === "holdings") body = walletHoldings(r);
  else if (tab === "market") body = walletListings(r);
  else body = `<div class="card tablewrap"><table>
        <thead><tr><th>Date</th><th>Type</th><th class="num">Amount</th><th>Campaign</th><th>Note</th></tr></thead>
        <tbody>${r.history.map(t => `<tr>
          <td>${esc(t.date)}</td><td>${pill(t.type)}</td><td class="num">${money(t.amount)}</td>
          <td>${esc(t.campaignId)}</td><td class="small">${esc(t.note)}</td></tr>`).join("")}</tbody></table></div>`;

  app().innerHTML = `
    <div class="head">
      <div><h1>My portfolio</h1><p class="muted">${esc(r.type)} · FundBridge is a simulation: no real money moves.</p></div>
      <div class="row">
        <button onclick="depositDialog()">Add demo funds</button>
        <button onclick="doAction('walletReport', {})">Save wallet report</button>
      </div>
    </div>

    <div class="kpis">
      <div class="card"><p class="small muted">Available cash</p><p class="bignum">${money(r.available)}</p><p class="small muted">Ready to invest</p></div>
      <div class="card"><p class="small muted">Portfolio value</p><p class="bignum">${money(r.currentValue)}</p><p class="small muted">${money(r.held)} of it held in escrow</p></div>
      <div class="card"><p class="small muted">Put into startups</p><p class="bignum">${money(r.totalPutIn)}</p><p class="small muted">${money(r.cashReturned)} paid back so far</p></div>
      <div class="card"><p class="small muted">Net gain or loss</p><p class="bignum">${gainText(r.netGain, r.netGainPercent)}</p>
        <p class="small muted">Realised ${gainText(r.realisedGain)} · paper ${gainText(r.unrealisedGain)}</p></div>
    </div>

    <div class="two" style="margin-top:16px">
      <div class="card"><h3>By deal type</h3><p class="small muted" style="margin:2px 0 12px">Current value of what you hold</p>
        ${breakdownBars(r.byType, typeLabel)}</div>
      <div class="card"><h3>By sector</h3><p class="small muted" style="margin:2px 0 12px">Spreading across sectors lowers risk</p>
        ${breakdownBars(r.bySector, x => x)}</div>
    </div>
    <div style="margin-top:16px">${limit}</div>
    ${r.news && r.news.length > 0 ? `<div class="card" style="margin-top:16px"><h3>News from your companies</h3><div class="stack" style="margin-top:10px">${updatesHtml(r.news, true)}</div></div>` : ""}

    <div class="tabs" style="margin-top:24px">
      <button class="${tab === "holdings" ? "on" : ""}" onclick="renderWallet('holdings')">Holdings</button>
      <button class="${tab === "market" ? "on" : ""}" onclick="renderWallet('market')">My listings</button>
      <button class="${tab === "history" ? "on" : ""}" onclick="renderWallet('history')">History</button>
    </div>
    ${body}`;
}

/** One card per holding, showing the numbers that matter for its deal type. */
function walletHoldings(r) {
  if (r.holdings.length === 0) return `<div class="card"><p>No investments yet. Browse live campaigns to start.</p></div>`;
  return `<div class="grid">${r.holdings.map(h => {
    let detail = "";
    if (h.type === "EQUITY") {
      detail = `
        <div class="metric"><span>You own</span><b>${Number(h.shares).toLocaleString("en-US")} shares · ${h.ownershipPercent.toFixed(4)}% of the company</b></div>
        <div class="metric"><span>Price paid → now</span><b>${money(h.pricePaid)} → ${money(h.currentPrice)} per share</b></div>
        ${h.listedShares > 0 ? `<div class="metric"><span>Listed for sale</span><b>${Number(h.listedShares).toLocaleString("en-US")} shares</b></div>` : ""}`;
    } else if (h.type === "SAFE") {
      detail = `
        <div class="metric"><span>Valuation cap</span><b>${money0(h.safeCap)}</b></div>
        <div class="metric"><span>Ownership if it converts at the cap</span><b>${h.ownershipAtCap.toFixed(4)}% of the company</b></div>
        <p class="small muted">A SAFE becomes shares at the next funding round, at the cap or lower.</p>`;
    } else {
      detail = `
        <div class="metric"><span>Your share of monthly revenue</span><b>${h.revenuePoolPercent.toFixed(3)}%</b></div>
        <div class="metric"><span>Estimated payout at recent revenue</span><b>${money(h.estimatedMonthly)} / month</b></div>
        <div class="metric"><span>Repaid so far</span><b>${money(h.cashReturned)} of ${money(h.repaymentCap)}</b></div>
        <div class="progress"><div class="fill" style="width:${Math.min(100, h.repaidPercent)}%"></div></div>`;
    }
    const actions = (h.canCancel ? `<button class="small danger" onclick="cancelInvestment('${esc(h.id)}', '${esc(h.company)}')">Cancel</button>` : "")
      + (h.canSell ? `<button class="small" onclick="renderCampaign('${esc(h.campaignId)}')">Sell on the market</button>` : "")
      + (h.type === "EQUITY" && h.status === "ISSUED" && !h.canSell && h.unlockDate ? `<span class="small muted">Tradeable from ${esc(h.unlockDate)}</span>` : "");
    return `<article class="card camp">
      <div class="row" style="justify-content:space-between">
        <div class="row">${pill(h.status)} ${pill(typeLabel(h.type), "type")} ${h.origin === "SECONDARY" ? pill("BOUGHT ON MARKET", "SECONDARY") : ""}</div>
        <span class="small muted">${esc(h.id)} · ${esc(h.date)}</span>
      </div>
      <h3><button class="link" style="font-size:18px" onclick="renderCampaign('${esc(h.campaignId)}')">${esc(h.company)}</button></h3>
      <p class="small muted">${esc(h.sector)} · campaign ${esc(h.campaignStatus)}</p>
      <div class="facts">
        <div><b>${money0(h.cost)}</b>put in</div>
        <div><b>${money0(h.currentValue)}</b>value now</div>
        <div><b>${gainText(h.gain, h.gainPercent)}</b>gain / loss</div>
      </div>
      ${detail}
      ${h.cashReturned > 0 && h.type !== "REVENUE_SHARE" ? `<div class="metric"><span>Paid out to you</span><b>${money(h.cashReturned)}</b></div>` : ""}
      ${actions ? `<div class="row">${actions}</div>` : ""}
    </article>`;
  }).join("")}</div>`;
}

function walletListings(r) {
  if (r.listings.length === 0) return `<div class="card"><p>You have not listed any shares. Open a funded equity company you hold to sell shares on the secondary market.</p></div>`;
  return `<div class="card tablewrap"><table>
    <thead><tr><th>Listing</th><th>Company</th><th>Status</th><th class="num">Shares left</th><th class="num">Price</th><th></th></tr></thead>
    <tbody>${r.listings.map(l => `<tr><td>${esc(l.id)}<br><span class="small muted">${esc(l.date)}</span></td>
      <td><button class="link" onclick="renderCampaign('${esc(l.campaignId)}')">${esc(l.company)}</button></td>
      <td>${pill(l.status)}</td><td class="num">${l.remaining.toLocaleString("en-US")} of ${l.shares.toLocaleString("en-US")}</td>
      <td class="num">${money(l.price)}</td>
      <td>${l.status === "OPEN" ? `<button class="small" onclick="cancelListing('${esc(l.id)}', '')">Cancel</button>` : ""}</td></tr>`).join("")}</tbody></table></div>`;
}

function cancelInvestment(investmentId, company) {
  confirmBox("Cancel this investment?", `Your money in ${company} goes back to Available. You can cancel while the campaign is live and more than 2 days remain.`,
    "Cancel investment", () => doAction("cancel", { investmentId }, () => renderWallet()), true);
}

function depositDialog() {
  openModal(`
    <h2>Add demo funds</h2>
    <p class="muted small">FundBridge does not handle real money. Add up to $100,000 of demo money at a time.</p>
    <label for="dp-amount">Amount (USD)</label><input id="dp-amount" inputmode="decimal" value="1000">
    <div class="actions"><button onclick="closeModal()">Cancel</button><button class="primary" id="dp-go">Add funds</button></div>`);
  $("dp-go").onclick = async () => {
    const r = await doAction("deposit", { amount: $("dp-amount").value });
    if (r) { closeModal(); renderWallet(); }
  };
}


// =====================================================================
//  Investor updates (founder news) and the AI Copilot
// =====================================================================

function updatesHtml(list, showCompany) {
  if (!list || list.length === 0) return "";
  return list.map(u => `<div class="update">
      <div class="row small muted" style="justify-content:space-between">
        <span>${showCompany ? `<button class="link" onclick="renderCampaign('${esc(u.campaignId)}')">${esc(u.company)}</button> · ` : ""}${esc(u.date)}</span>
      </div>
      <h4>${esc(u.title)}</h4>
      <p class="small">${esc(u.body)}</p>
    </div>`).join("");
}

function updateDialog(id, company) {
  openModal(`
    <h2>Post an update: ${esc(company)}</h2>
    <p class="muted small">Tell your investors what happened. Write rough notes and let the AI draft it, then edit before posting.</p>
    <label for="up-notes">Your notes</label>
    <textarea id="up-notes" placeholder="e.g. opened 2 new kiosks, hired a barista trainer, sales up but rent went up too"></textarea>
    <button class="ai" id="up-draft" style="margin-top:8px">Draft with AI</button>
    <div id="up-ai"></div>
    <label for="up-title">Title</label><input id="up-title" maxlength="80">
    <label for="up-body">Update</label><textarea id="up-body" style="min-height:140px"></textarea>
    <div id="up-error"></div>
    <div class="actions"><button onclick="closeModal()">Cancel</button><button class="primary" id="up-go">Post update</button></div>`);
  $("up-draft").onclick = async () => {
    $("up-ai").innerHTML = `<p class="small muted" style="margin-top:8px"><span class="spin"></span>Drafting...</p>`;
    const r = await api("draftUpdate", { id, notes: $("up-notes").value });
    if (!r.ok) { $("up-ai").innerHTML = inlineError(r); return; }
    $("up-title").value = r.title;
    $("up-body").value = r.body;
    $("up-ai").innerHTML = `<p class="small muted" style="margin-top:8px">Drafted by AI from your notes. Check every fact before posting.</p>`;
  };
  $("up-go").onclick = async () => {
    const r = await api("postUpdate", { id, title: $("up-title").value, body: $("up-body").value });
    if (!r.ok) { $("up-error").innerHTML = inlineError(r); return; }
    closeModal(); toast(r.message); renderFounder();
  };
}

/** Copilot panel on the investor's Browse page: questions across every campaign and your portfolio. */
function copilotPanel() {
  return `<div class="aibox" style="margin-bottom:20px">
    <div class="row" style="justify-content:space-between"><h3>FundBridge Copilot (AI)</h3>
      <span class="small muted">Compares every campaign and your portfolio · numbers calculated by FundBridge</span></div>
    <div id="cp-log" class="stack" style="margin-top:10px"></div>
    <form class="row" id="cp-form" style="margin-top:10px" onsubmit="return false">
      <label for="cp-q" class="hidden">Ask the Copilot</label>
      <input id="cp-q" maxlength="300" style="flex:1" placeholder="e.g. Which live campaigns have the lowest valuation multiple? How diversified is my portfolio?">
      <button type="submit" class="ai">Ask Copilot</button>
    </form>
    <div class="row small" style="margin-top:8px">
      <button type="button" class="link" onclick="askCopilot('Compare the live campaigns by risk and valuation multiple.')">Compare live campaigns</button>
      <button type="button" class="link" onclick="askCopilot('How diversified is my portfolio, and what am I most exposed to?')">Check my portfolio</button>
      <button type="button" class="link" onclick="askCopilot('Which shares can I buy on the secondary market right now?')">Secondary market</button>
    </div>
  </div>`;
}

/** Turns [C002] in the AI's answer into links that open the campaign. */
function linkCampaignIds(text) {
  return esc(text).replace(/\[(C\d{3})\]/g, (m, id) => `<button class="link" onclick="renderCampaign('${id}')">[${id}]</button>`);
}

async function askCopilot(question) {
  const q = (question || $("cp-q").value).trim();
  if (!q) return;
  $("cp-q").value = "";
  const n = document.querySelectorAll("#cp-log .q").length;
  const boxId = "cp-answer-" + n;
  $("cp-log").insertAdjacentHTML("beforeend", `<div class="q"><p class="small"><b>You:</b> ${esc(q)}</p><div id="${boxId}" class="small" style="margin-top:4px"><span class="spin"></span>Thinking...</div></div>`);
  const r = await api("copilot", { question: q });
  if (!$(boxId)) return;
  $(boxId).innerHTML = r.ok
    ? `<p class="raw">${linkCampaignIds(r.raw)}</p><p class="disclaimer">${esc(r.disclaimer)}</p>`
    : `<span class="exception-name">${esc(r.exception)} caught</span> ${esc(r.error)}`;
}

start();
