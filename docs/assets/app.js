/* Mods Wiki — tiny dependency-free enhancements */
(function () {
  "use strict";

  // Copy buttons for code blocks
  document.querySelectorAll(".copy-btn").forEach(function (btn) {
    btn.addEventListener("click", function () {
      var wrap = btn.closest(".code");
      var code = wrap ? wrap.querySelector("pre code") : null;
      if (!code) return;

      var text = code.textContent;
      var done = function () {
        var original = btn.dataset.label || btn.textContent;
        btn.dataset.label = original;
        btn.textContent = "Copied!";
        btn.classList.add("done");
        window.setTimeout(function () {
          btn.textContent = original;
          btn.classList.remove("done");
        }, 1600);
      };

      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(done, function () {
          fallbackCopy(text, done);
        });
      } else {
        fallbackCopy(text, done);
      }
    });
  });

  function fallbackCopy(text, done) {
    var ta = document.createElement("textarea");
    ta.value = text;
    ta.setAttribute("readonly", "");
    ta.style.position = "fixed";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.select();
    try {
      document.execCommand("copy");
      done();
    } catch (err) {
      /* ignore */
    }
    document.body.removeChild(ta);
  }

  // Highlight the current section in the table of contents
  var tocLinks = Array.prototype.slice.call(document.querySelectorAll(".toc a[href^='#']"));
  if (tocLinks.length && "IntersectionObserver" in window) {
    var targets = tocLinks
      .map(function (a) {
        return document.getElementById(a.getAttribute("href").slice(1));
      })
      .filter(Boolean);

    var byId = {};
    tocLinks.forEach(function (a) {
      byId[a.getAttribute("href").slice(1)] = a;
    });

    var observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          var link = byId[entry.target.id];
          if (!link) return;
          if (entry.isIntersecting) {
            tocLinks.forEach(function (a) {
              a.classList.remove("active");
              a.style.color = "";
              a.style.background = "";
            });
            link.classList.add("active");
            link.style.color = "var(--text)";
            link.style.background = "rgba(255, 255, 255, 0.05)";
          }
        });
      },
      { rootMargin: "-90px 0px -65% 0px", threshold: 0 }
    );

    targets.forEach(function (t) {
      observer.observe(t);
    });
  }

  // Footer year
  document.querySelectorAll("[data-year]").forEach(function (el) {
    el.textContent = String(new Date().getFullYear());
  });
})();
