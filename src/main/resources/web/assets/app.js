/* DSRbuild client. Talks only to /api on this same origin. No money arithmetic
   happens here — every figure is computed and formatted by the server, the one
   source of truth — so the browser only displays and collects. */
(function () {
  "use strict";

  // ---------- tiny DOM + fetch helpers ----------
  function $(id) { return document.getElementById(id); }
  function h(tag, attrs, kids) {
    var e = document.createElement(tag);
    if (attrs) for (var k in attrs) {
      if (k === "class") e.className = attrs[k];
      else if (k === "text") e.textContent = attrs[k];
      else if (attrs[k] !== null && attrs[k] !== undefined) e.setAttribute(k, attrs[k]);
    }
    (kids || []).forEach(function (c) { e.appendChild(typeof c === "string" ? document.createTextNode(c) : c); });
    return e;
  }
  function rupees(s) { return "\u20b9" + s; }

  async function api(method, path, body) {
    var opt = { method: method, headers: {} };
    if (body !== undefined) { opt.headers["Content-Type"] = "application/json"; opt.body = JSON.stringify(body); }
    var res = await fetch("/api" + path, opt);
    var text = await res.text();
    var data = text ? JSON.parse(text) : {};
    if (!res.ok) throw new Error(data.error || ("request failed (" + res.status + ")"));
    return data;
  }

  var flashTimer;
  function flash(msg, level) {
    var f = $("flash");
    f.textContent = msg;
    f.setAttribute("data-level", level || "");
    f.hidden = false;
    clearTimeout(flashTimer);
    if (level !== "bad") flashTimer = setTimeout(function () { f.hidden = true; }, 4000);
  }
  function fail(e) { flash(e.message || String(e), "bad"); }

  // ---------- state ----------
  var state = { items: [], projects: [], gstPresets: [], kinds: [], units: [], today: "", overheadsSuggestion: "15" };
  var editingItem = null;    // code being edited, or null for new
  var editingProject = null; // id being edited, or null for new
  var openProject = null;    // id of the estimate shown in the abstract panel
  var rateMode = "direct";

  async function reload() {
    state = await api("GET", "/state");
    $("data-file").textContent = state.dataFile;
    fillUnitList();
    renderItems();
    renderProjects();
    fillLineItemSelect();
    if (openProject) { try { await showAbstract(openProject); } catch (e) { openProject = null; } }
  }

  // ---------- tabs ----------
  function wireTabs() {
    var tabs = Array.prototype.slice.call(document.querySelectorAll(".tab"));
    tabs.forEach(function (t) {
      t.addEventListener("click", function () {
        tabs.forEach(function (o) {
          var on = o === t;
          o.setAttribute("aria-selected", on ? "true" : "false");
          $("tab-" + o.getAttribute("data-tab")).hidden = !on;
        });
      });
    });
  }

  // ==================== LIBRARY ====================
  function fillUnitList() {
    var dl = $("unit-list");
    dl.textContent = "";
    state.units.forEach(function (u) { dl.appendChild(h("option", { value: u })); });
  }

  function renderItems() {
    var q = ($("lib-search").value || "").trim().toLowerCase();
    var rows = state.items.filter(function (it) {
      return !q || it.code.toLowerCase().indexOf(q) >= 0 || it.description.toLowerCase().indexOf(q) >= 0;
    });
    var table = $("items");
    table.textContent = "";
    $("items-empty").hidden = state.items.length > 0;
    if (!rows.length) return;
    table.appendChild(h("thead", {}, [row("th", ["Code", "Description", "Unit", "Rate", "GST", "Status", ""])]));
    var body = h("tbody");
    rows.forEach(function (it) {
      var status = it.confirmed ? chip("green", "confirmed") : chip("amber", "unconfirmed");
      var tr = h("tr", {}, [
        td(it.code, "mono"), td(it.description), td(it.unit),
        td(rupees(it.effectiveRate) + "/" + it.unit, "mono"),
        td(it.gstPercent + "%"),
        cell([status, it.hasAnalysis ? chip("", "analysis") : null]),
        cell([btn("Edit", function () { editItem(it.code); })])
      ]);
      body.appendChild(tr);
    });
    table.appendChild(body);
  }

  function gstPresetOptions(select, selectedBp) {
    select.textContent = "";
    var matched = false;
    state.gstPresets.forEach(function (p) {
      var o = h("option", { value: String(p.bp) }, [p.label]);
      if (selectedBp === p.bp) { o.selected = true; matched = true; }
      select.appendChild(o);
    });
    var custom = h("option", { value: "custom" }, ["Custom rate\u2026"]);
    if (selectedBp !== undefined && !matched) custom.selected = true;
    select.appendChild(custom);
    toggleGstCustom();
  }
  function toggleGstCustom() { $("gst-custom-field").hidden = $("i-gst").value !== "custom"; }

  function setRateMode(mode) {
    rateMode = mode;
    Array.prototype.slice.call(document.querySelectorAll("#rate-mode button")).forEach(function (b) {
      b.setAttribute("aria-pressed", b.getAttribute("data-mode") === mode ? "true" : "false");
    });
    $("direct-field").hidden = mode !== "direct";
    $("analysis-field").hidden = mode !== "analysis";
  }

  function addComponentRow(c) {
    var kindSel = h("select", { "aria-label": "Component kind" });
    state.kinds.forEach(function (k) {
      var o = h("option", { value: k.code }, [k.label]);
      if (c && c.kind === k.code) o.selected = true;
      kindSel.appendChild(o);
    });
    var desc = h("input", { type: "text", placeholder: "description", "aria-label": "Component description" });
    var unit = h("input", { type: "text", placeholder: "unit", "aria-label": "Component unit" });
    var coeff = h("input", { type: "text", inputmode: "decimal", placeholder: "coefficient", "aria-label": "Coefficient" });
    var rate = h("input", { type: "text", inputmode: "decimal", placeholder: "basic rate \u20b9", "aria-label": "Basic rate" });
    if (c) { desc.value = c.description; unit.value = c.unit; coeff.value = c.coefficient; rate.value = c.basicRateInput; }
    var rowEl = h("div", { class: "comp-row" });
    var remove = btn("Remove", function () { rowEl.remove(); });
    [field("Kind", kindSel), field("Description", desc), field("Unit", unit),
     field("Coefficient", coeff), field("Basic rate \u20b9", rate), remove].forEach(function (x) { rowEl.appendChild(x); });
    $("comp-rows").appendChild(rowEl);
  }
  function field(label, input) {
    var id = "c" + Math.random().toString(36).slice(2, 8);
    input.id = id;
    return h("div", { class: "field" }, [h("label", { for: id }, [label]), input]);
  }

  function collectComponents() {
    var out = [];
    Array.prototype.slice.call(document.querySelectorAll("#comp-rows .comp-row")).forEach(function (r) {
      var sel = r.querySelector("select");
      var inp = r.querySelectorAll("input");
      out.push({ kind: sel.value, description: inp[0].value, unit: inp[1].value,
                 coefficient: inp[2].value, basicRate: inp[3].value });
    });
    return out;
  }

  function openItemEditor(title) {
    $("item-editor-title").textContent = title;
    $("item-editor").hidden = false;
    $("item-editor").scrollIntoView({ behavior: "smooth", block: "nearest" });
  }
  function resetItemForm() {
    $("item-form").reset();
    $("comp-rows").textContent = "";
    $("derived-rate").textContent = "";
    $("i-overheads").placeholder = state.overheadsSuggestion;
    gstPresetOptions($("i-gst"));
    setRateMode("direct");
    $("item-delete").hidden = true;
  }

  function newItem() {
    editingItem = null;
    resetItemForm();
    openItemEditor("Add an item");
  }

  async function editItem(code) {
    try {
      var it = await api("GET", "/item?code=" + encodeURIComponent(code));
      editingItem = it.code;
      resetItemForm();
      $("i-code").value = it.code; $("i-unit").value = it.unit; $("i-desc").value = it.description;
      $("i-hsn").value = it.hsnSac; $("i-gst-source").value = it.gstSource; $("i-source").value = it.source;
      $("i-date").value = it.effectiveDate || ""; $("i-confirmed").checked = it.confirmed;
      gstPresetOptions($("i-gst"), it.gstBp);
      if ($("i-gst").value === "custom") $("i-gst-custom").value = it.gstPercent;
      if (it.useAnalysisRate && it.analysis.length) {
        setRateMode("analysis");
        it.analysis.forEach(addComponentRow);
        $("i-overheads").value = it.overheadsPercent;
        $("derived-rate").innerHTML = "";
        $("derived-rate").append("Current built-up rate: ",
          h("strong", { text: rupees(it.builtUpRate) + "/" + it.unit }),
          "  (materials/labour/machinery " + rupees(it.subtotal) + " + overheads " + rupees(it.overheads) + ")");
      } else {
        setRateMode("direct");
        $("i-rate").value = it.directRateInput;
      }
      var delBtn = $("item-delete");
      delBtn.hidden = false;
      delBtn.textContent = it.usedIn.length ? "Delete item (used in " + it.usedIn.length + " estimate" + (it.usedIn.length > 1 ? "s" : "") + ")" : "Delete item";
      delBtn.setAttribute("data-used", it.usedIn.join(", "));
      openItemEditor("Edit " + it.code);
    } catch (e) { fail(e); }
  }

  function itemBody() {
    var gstVal = $("i-gst").value;
    var gstPercent = gstVal === "custom" ? $("i-gst-custom").value
      : String(Number(gstVal) / 100); // preset bp -> percent string for the server to re-parse
    var body = {
      code: $("i-code").value, unit: $("i-unit").value, description: $("i-desc").value,
      hsnSac: $("i-hsn").value, gstPercent: gstPercent, gstSource: $("i-gst-source").value,
      source: $("i-source").value, effectiveDate: $("i-date").value, confirmed: $("i-confirmed").checked,
      rateMode: rateMode
    };
    if (rateMode === "analysis") { body.analysis = collectComponents(); body.overheadsPercent = $("i-overheads").value; }
    else body.rate = $("i-rate").value;
    return body;
  }

  async function saveItem(e) {
    e.preventDefault();
    try {
      var body = itemBody();
      if (editingItem) await api("PUT", "/item?code=" + encodeURIComponent(editingItem), body);
      else await api("POST", "/item", body);
      $("item-editor").hidden = true;
      await reload();
      flash("Item saved.", "ok");
    } catch (err) { fail(err); }
  }

  async function deleteItem() {
    if (!editingItem) return;
    var used = $("item-delete").getAttribute("data-used");
    var msg = used ? "Delete \"" + editingItem + "\"? It is used in: " + used + ". Those estimates will show the line as not priced." : "Delete \"" + editingItem + "\"?";
    if (!window.confirm(msg)) return;
    try {
      await api("DELETE", "/item?code=" + encodeURIComponent(editingItem));
      $("item-editor").hidden = true;
      await reload();
      flash("Item deleted.", "ok");
    } catch (e) { fail(e); }
  }

  // ==================== ESTIMATES ====================
  function renderProjects() {
    var table = $("projects");
    table.textContent = "";
    $("projects-empty").hidden = state.projects.length > 0;
    if (!state.projects.length) return;
    table.appendChild(h("thead", {}, [row("th", ["Estimate", "Location", "Cost index", "Lines", "Grand total", "Status", ""])]));
    var body = h("tbody");
    state.projects.forEach(function (p) {
      var status = p.lineCount === 0 ? chip("", "empty") : (p.draft ? chip("amber", "DRAFT") : chip("green", "ready"));
      body.appendChild(h("tr", {}, [
        td(p.name), td(p.location || "\u2014"), td(p.costIndexPercent + "%"),
        td(String(p.lineCount)), td(rupees(p.grandTotal), "mono"), cell([status]),
        cell([btn("Open", function () { openEstimate(p.id); }), btn("Edit", function () { editProject(p.id); })])
      ]));
    });
    table.appendChild(body);
  }

  function openProjectEditor(title) {
    $("project-editor-title").textContent = title;
    $("project-editor").hidden = false;
  }
  function newProject() {
    editingProject = null;
    $("project-form").reset();
    $("p-index").value = "100";
    $("project-delete").hidden = true;
    openProjectEditor("New estimate");
  }
  async function editProject(id) {
    try {
      var est = await api("GET", "/project?id=" + encodeURIComponent(id));
      var p = est.project;
      editingProject = id;
      $("p-name").value = p.name; $("p-location").value = p.location;
      $("p-index").value = p.costIndexInput; $("p-index-note").value = p.costIndexNote;
      $("project-delete").hidden = false;
      openProjectEditor("Edit estimate");
    } catch (e) { fail(e); }
  }
  async function saveProject(e) {
    e.preventDefault();
    var body = { name: $("p-name").value, location: $("p-location").value,
                 costIndexPercent: $("p-index").value, costIndexNote: $("p-index-note").value };
    try {
      var r;
      if (editingProject) r = await api("PUT", "/project?id=" + encodeURIComponent(editingProject), body);
      else r = await api("POST", "/project", body);
      $("project-editor").hidden = true;
      openProject = r.project.id;
      await reload();
      flash("Estimate saved.", "ok");
    } catch (err) { fail(err); }
  }
  async function deleteProject() {
    if (!editingProject) return;
    if (!window.confirm("Delete this estimate?")) return;
    try {
      await api("DELETE", "/project?id=" + encodeURIComponent(editingProject));
      $("project-editor").hidden = true;
      if (openProject === editingProject) { openProject = null; $("abstract-panel").hidden = true; }
      await reload();
      flash("Estimate deleted.", "ok");
    } catch (e) { fail(e); }
  }

  async function openEstimate(id) {
    $("project-editor").hidden = true;
    await showAbstract(id);
    $("abstract-panel").scrollIntoView({ behavior: "smooth", block: "start" });
  }

  function fillLineItemSelect() {
    var sel = $("l-item");
    var keep = sel.value;
    sel.textContent = "";
    sel.appendChild(h("option", { value: "" }, ["\u2014 choose a library item \u2014"]));
    state.items.forEach(function (it) {
      sel.appendChild(h("option", { value: it.code }, [it.code + " \u2014 " + it.description + " (per " + it.unit + ")"]));
    });
    if (keep) sel.value = keep;
    showLineItemInfo();
  }
  function showLineItemInfo() {
    var code = $("l-item").value;
    var info = $("line-item-info");
    info.textContent = "";
    if (!code) return;
    var it = state.items.filter(function (x) { return x.code === code; })[0];
    if (!it) return;
    info.append("Rate ", h("strong", { text: rupees(it.effectiveRate) + " per " + it.unit }),
      " \u00b7 GST " + it.gstPercent + "% \u00b7 " + (it.confirmed ? "confirmed" : "NOT yet confirmed \u2014 estimate will be DRAFT"),
      " \u00b7 enter the quantity in " + it.unit + ".");
  }

  async function addLine(e) {
    e.preventDefault();
    try {
      await api("POST", "/line?id=" + encodeURIComponent(openProject),
        { itemCode: $("l-item").value, quantity: $("l-qty").value });
      $("l-qty").value = "";
      await reload();
    } catch (err) { fail(err); }
  }

  async function removeLine(index) {
    try {
      await api("DELETE", "/line?id=" + encodeURIComponent(openProject) + "&n=" + index);
      await reload();
    } catch (e) { fail(e); }
  }

  async function showAbstract(id) {
    var est = await api("GET", "/project?id=" + encodeURIComponent(id));
    openProject = id;
    $("abstract-panel").hidden = false;
    var v = $("abstract-verdict");
    v.className = "result-primary";
    v.textContent = "";
    var p = est.project;
    var head = h("div", {}, [
      h("div", { class: "k", text: p.name + (p.location ? " \u00b7 " + p.location : "") + " \u00b7 cost index " + p.costIndexPercent + "%" }),
      h("div", { class: "v", text: rupees(est.grandTotal) })
    ]);
    v.appendChild(head);
    var sub;
    if (est.draft) {
      var bits = [];
      if (est.missingCount) bits.push(est.missingCount + " line(s) not in the library");
      if (est.unconfirmedCount) bits.push(est.unconfirmedCount + " unconfirmed rate(s)");
      sub = "DRAFT \u2014 " + (bits.length ? bits.join(", ") + ". " : "") + "Confirm every figure before tendering or filing.";
    } else if (est.ready) {
      sub = "All lines priced against confirmed rates.";
    } else {
      sub = "Add BOQ lines to price this estimate.";
    }
    v.appendChild(h("div", { class: "sub", text: sub }));

    // line rows
    var table = $("abstract-rows");
    table.textContent = "";
    var header = ["#", "Code", "Description", "Unit", "Qty", "Rate", "Amount", "Indexed", "GST %", "GST", "Total", ""];
    table.appendChild(h("thead", {}, [row("th", header)]));
    var body = h("tbody");
    est.rows.forEach(function (r, i) {
      var tr;
      if (!r.priced) {
        tr = h("tr", { class: "err" }, [
          labelled("#", String(i + 1)), labelled("Code", r.itemCode),
          labelledSpan("", (r.found ? "AMOUNT TOO LARGE TO PRICE" : "NOT IN LIBRARY") + " \u2014 this line is not priced", 9),
          cell([btn("Remove", function () { removeLine(i); })])
        ]);
      } else {
        tr = h("tr", r.confirmed ? {} : { class: "unconfirmed" }, [
          labelled("#", String(i + 1)),
          labelled("Code", r.itemCode + (r.confirmed ? "" : " *"), r.confirmed ? "mono" : "mono flag"),
          labelled("Description", r.description),
          labelled("Unit", r.unit),
          labelledNum("Qty", r.quantity),
          labelledNum("Rate", rupees(r.rate)),
          labelledNum("Amount", rupees(r.base)),
          labelledNum("Indexed", rupees(r.indexed)),
          labelledNum("GST %", r.gstPercent + "%"),
          labelledNum("GST", rupees(r.gst)),
          labelledNum("Total", rupees(r.total)),
          cell([btn("Remove", function () { removeLine(i); })])
        ]);
      }
      body.appendChild(tr);
    });
    table.appendChild(body);

    // totals breakdown
    var tot = $("abstract-totals");
    tot.textContent = "";
    tot.appendChild(breakdownRow("Amount before cost index", rupees(est.baseTotal), "sub"));
    tot.appendChild(breakdownRow("Indexed amount (taxable)", rupees(est.indexedTotal), "sub"));
    est.taxGroups.forEach(function (g) {
      tot.appendChild(breakdownRow("GST at " + g.gstPercent + "% on " + rupees(g.taxable), rupees(g.gst), "sub"));
    });
    tot.appendChild(breakdownRow("Total GST", rupees(est.gstTotal), "sub"));
    tot.appendChild(breakdownRow("Grand total", rupees(est.grandTotal), "total"));

    // findings
    var fl = $("abstract-findings");
    fl.textContent = "";
    est.findings.forEach(function (f) {
      var cls = f.severity === "BLOCKER" ? "bad" : "warn";
      fl.appendChild(h("li", { class: cls }, [h("strong", { text: f.severity === "BLOCKER" ? "blocker" : "check" }),
        " " + f.where + ": " + f.message]));
    });
    if (!est.findings.length) fl.appendChild(h("li", { text: "No issues flagged." }));

    $("open-abstract").href = "/api/abstract.html?id=" + encodeURIComponent(id);
    $("csv-abstract").href = "/api/abstract.csv?id=" + encodeURIComponent(id);
  }

  // ---------- small builders ----------
  function row(tag, cells) { return h("tr", {}, cells.map(function (c) { return h(tag, {}, [c]); })); }
  function td(text, cls) { return h("td", cls ? { class: cls } : {}, [text]); }
  function cell(kids) { return h("td", {}, kids.filter(Boolean)); }
  function labelled(label, text, cls) { var a = cls ? { class: cls, "data-label": label } : { "data-label": label }; return h("td", a, [text]); }
  function labelledNum(label, text) { return h("td", { class: "num", "data-label": label }, [text]); }
  function labelledSpan(label, text, span) { return h("td", { colspan: span, "data-label": label }, [h("strong", { text: text })]); }
  function breakdownRow(label, value, cls) {
    return h("tr", { class: cls }, [h("td", {}, [label]), h("td", { class: "num" }, [value])]);
  }
  function chip(color, text) { return h("span", { class: "chip" + (color ? " " + color : "") }, [text]); }
  function btn(label, fn) { var b = h("button", { type: "button" }, [label]); b.addEventListener("click", fn); return b; }

  // ---------- wire up ----------
  function init() {
    wireTabs();
    $("lib-search").addEventListener("input", renderItems);
    $("new-item").addEventListener("click", newItem);
    $("item-cancel").addEventListener("click", function () { $("item-editor").hidden = true; });
    $("item-delete").addEventListener("click", deleteItem);
    $("item-form").addEventListener("submit", saveItem);
    $("i-gst").addEventListener("change", toggleGstCustom);
    $("add-comp").addEventListener("click", function () { addComponentRow(); });
    Array.prototype.slice.call(document.querySelectorAll("#rate-mode button")).forEach(function (b) {
      b.addEventListener("click", function () { setRateMode(b.getAttribute("data-mode")); });
    });

    $("new-project").addEventListener("click", newProject);
    $("project-cancel").addEventListener("click", function () { $("project-editor").hidden = true; });
    $("project-delete").addEventListener("click", deleteProject);
    $("project-form").addEventListener("submit", saveProject);
    $("line-form").addEventListener("submit", addLine);
    $("l-item").addEventListener("change", showLineItemInfo);

    reload().catch(fail);
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", init);
  else init();
})();
