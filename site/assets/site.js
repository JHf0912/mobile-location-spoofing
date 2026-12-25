(function () {
  'use strict';

  var root = document.documentElement;
  var header = document.querySelector('.site-header');

  // 吸顶导航：滚动后出现阴影（rAF 节流，passive 监听，不阻塞滚动）
  if (header) {
    var ticking = false;
    var updateHeader = function () {
      header.classList.toggle('is-scrolled', window.scrollY > 8);
      ticking = false;
    };
    window.addEventListener('scroll', function () {
      if (!ticking) {
        ticking = true;
        window.requestAnimationFrame(updateHeader);
      }
    }, { passive: true });
    updateHeader();
  }

  // 文字/卡片瀑布式淡入：IntersectionObserver，逐项 --d 延迟；no-JS / reduced-motion 时内容直接可见
  var reduce = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  var reveals = Array.prototype.slice.call(document.querySelectorAll('.reveal'));

  if (!reduce && root.classList.contains('js')) {
    if (!('IntersectionObserver' in window)) {
      reveals.forEach(function (el) { el.classList.add('in'); });
    } else {
      // 给同一组内的条目按出现顺序分配延迟（0ms, 70ms, 140ms…）
      var groups = document.querySelectorAll('[data-reveal-group]');
      groups.forEach(function (group) {
        Array.prototype.forEach.call(group.querySelectorAll('.reveal'), function (el, i) {
          el.style.setProperty('--d', Math.min(i, 7) * 70 + 'ms');
        });
      });
      var io = new IntersectionObserver(function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) {
            entry.target.classList.add('in');
            io.unobserve(entry.target);
          }
        });
      }, { threshold: 0.12, rootMargin: '0px 0px -8% 0px' });
      reveals.forEach(function (el) { io.observe(el); });
    }
  } else {
    reveals.forEach(function (el) { el.classList.add('in'); });
  }

  // 下载页：从线上版本接口读取最新版本（纯文本写入，无 innerHTML）
  var versionNodes = document.querySelectorAll('[data-latest-version]');
  var notesNodes = document.querySelectorAll('[data-latest-notes]');
  var dateNodes = document.querySelectorAll('[data-latest-date]');
  var links = document.querySelectorAll('[data-download-link]');
  if (versionNodes.length || notesNodes.length) {
    fetch('/api/app/version', { headers: { 'Accept': 'application/json' } })
      .then(function (r) { return r.ok ? r.json() : Promise.reject(new Error('HTTP ' + r.status)); })
      .then(function (payload) {
        var latest = payload && payload.latest;
        if (!latest) return;
        // The candidate page ships before the release API switches to v0.2.3. Never downgrade the
        // visible candidate notice to the still-live older version while waiting for the release.
        var staticVersion = (versionNodes[0] && versionNodes[0].textContent || '')
          .trim().replace(/^v/i, '');
        if (String(latest.versionName || '').replace(/^v/i, '')
          .localeCompare(staticVersion, undefined, { numeric: true }) < 0) return;
        versionNodes.forEach(function (n) { n.textContent = 'v' + latest.versionName; });
        notesNodes.forEach(function (n) { n.textContent = latest.notes || ''; });
        dateNodes.forEach(function (n) {
          var d = new Date(latest.publishedAt || 0);
          if (d.getTime()) n.textContent = d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
        });
        links.forEach(function (a) { if (latest.downloadUrl) a.setAttribute('href', latest.downloadUrl); });
      })
      .catch(function () { /* 静态内容已可用，静默保留版本号与默认下载地址 */ });
  }
})();
