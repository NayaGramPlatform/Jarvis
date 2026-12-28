(function () {
  var html = document.documentElement;

  // Language initialization: URL param -> localStorage -> default English
  function applyLang(lang) {
    var safe = lang === "bn" ? "bn" : "en";
    html.setAttribute("lang", safe);
    try { localStorage.setItem("mirah_lang", safe); } catch (e) {}
    document.querySelectorAll("[data-set-lang]").forEach(function (btn) {
      btn.classList.toggle("active", btn.getAttribute("data-set-lang") === safe);
      btn.setAttribute("aria-pressed", btn.getAttribute("data-set-lang") === safe ? "true" : "false");
    });
    var titleEl = document.querySelector("title");
    if (titleEl) {
      var nextTitle = titleEl.getAttribute(safe === "bn" ? "data-title-bn" : "data-title-en");
      if (nextTitle) document.title = nextTitle;
    }
  }

  // Theme initialization
  function applyTheme(theme) {
    var safe = theme === "light" ? "light" : "dark";
    html.setAttribute("data-theme", safe);
    try { localStorage.setItem("mirah_theme", safe); } catch (e) {}
    var toggle = document.getElementById("theme-toggle");
    if (toggle) {
      toggle.textContent = safe === "dark" ? "☀ Light" : "☾ Dark";
      toggle.setAttribute("aria-label", safe === "dark" ? "Switch to light theme" : "Switch to dark theme");
    }
  }

  var params = new URLSearchParams(window.location.search);
  var urlLang = params.get("lang");
  var savedLang = null;
  try { savedLang = localStorage.getItem("mirah_lang"); } catch (e) {}
  applyLang(urlLang || savedLang || "bn");

  var savedTheme = null;
  try { savedTheme = localStorage.getItem("mirah_theme"); } catch (e) {}
  var prefersLight = window.matchMedia && window.matchMedia("(prefers-color-scheme: light)").matches;
  applyTheme(savedTheme || (prefersLight ? "light" : "dark"));

  document.addEventListener("DOMContentLoaded", function () {
    applyLang(html.getAttribute("lang") || "bn");
    applyTheme(html.getAttribute("data-theme") || "dark");

    document.querySelectorAll("[data-set-lang]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        applyLang(btn.getAttribute("data-set-lang"));
      });
    });

    var themeBtn = document.getElementById("theme-toggle");
    if (themeBtn) {
      themeBtn.addEventListener("click", function () {
        applyTheme(html.getAttribute("data-theme") === "dark" ? "light" : "dark");
      });
    }

    var printBtn = document.getElementById("print-btn");
    if (printBtn) {
      printBtn.addEventListener("click", function () { window.print(); });
    }

    // Reading progress bar & active TOC highlighting
    var bar = document.getElementById("progress-bar");
    var sections = Array.prototype.slice.call(document.querySelectorAll(".article-section"));
    var tocLinks = Array.prototype.slice.call(document.querySelectorAll(".toc a"));

    function onScroll() {
      if (bar) {
        var docH = document.documentElement.scrollHeight - window.innerHeight;
        var pct = docH > 0 ? Math.min(100, Math.max(0, (window.scrollY / docH) * 100)) : 0;
        bar.style.width = pct.toFixed(1) + "%";
      }
      if (sections.length && tocLinks.length) {
        var currentId = sections[0].id;
        sections.forEach(function (sec) {
          if (sec.getBoundingClientRect().top <= 130) currentId = sec.id;
        });
        tocLinks.forEach(function (link) {
          var href = link.getAttribute("href") || "";
          link.classList.toggle("active", href === "#" + currentId);
        });
      }
    }

    window.addEventListener("scroll", onScroll, { passive: true });
    onScroll();
  });
})();
