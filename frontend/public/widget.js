(function () {
  var script = document.currentScript;
  var origin = script && script.src ? new URL(script.src).origin : window.location.origin;

  function widgetUrl(slug, buy) {
    var url = origin + '/widget/' + encodeURIComponent(slug);
    return buy ? url + '?buy=1' : url;
  }

  function createFrame(slug, buy) {
    var iframe = document.createElement('iframe');
    iframe.src = widgetUrl(slug, buy);
    iframe.title = 'Продажа билетов';
    iframe.setAttribute('loading', 'lazy');
    iframe.setAttribute('allow', 'payment');
    iframe.style.cssText = 'width:100%;min-height:720px;border:0;border-radius:24px;background:#fff;';
    return iframe;
  }

  function mountInline(node) {
    var slug = node.getAttribute('data-event') || node.getAttribute('data-appticket-event');
    if (!slug || node.getAttribute('data-appticket-ready') === '1') return;
    node.setAttribute('data-appticket-ready', '1');
    node.appendChild(createFrame(slug, node.getAttribute('data-buy') === '1'));
  }

  function openOverlay(slug) {
    var existing = document.getElementById('appticket-widget-overlay');
    if (existing) existing.remove();
    var overlay = document.createElement('div');
    overlay.id = 'appticket-widget-overlay';
    overlay.style.cssText = 'position:fixed;inset:0;z-index:2147483000;background:rgba(0,0,0,.55);display:flex;align-items:center;justify-content:center;padding:16px;';
    var panel = document.createElement('div');
    panel.style.cssText = 'position:relative;width:min(760px,100%);max-height:92vh;overflow:auto;border-radius:24px;background:#fff;';
    var close = document.createElement('button');
    close.type = 'button';
    close.setAttribute('aria-label', 'Закрыть');
    close.textContent = '×';
    close.style.cssText = 'position:absolute;top:10px;right:10px;z-index:2;width:36px;height:36px;border:0;border-radius:50%;background:#111;color:#fff;font-size:22px;cursor:pointer;';
    close.onclick = function () { overlay.remove(); };
    overlay.onclick = function (event) { if (event.target === overlay) overlay.remove(); };
    var frame = createFrame(slug, true);
    frame.style.minHeight = '80vh';
    panel.appendChild(close);
    panel.appendChild(frame);
    overlay.appendChild(panel);
    document.body.appendChild(overlay);
  }

  function mountButtons() {
    document.querySelectorAll('[data-appticket-event]').forEach(function (node) {
      if (node.getAttribute('data-appticket-ready') === '1') return;
      if (node.tagName === 'BUTTON' || node.getAttribute('data-mode') === 'button') {
        node.setAttribute('data-appticket-ready', '1');
        node.addEventListener('click', function (event) {
          event.preventDefault();
          openOverlay(node.getAttribute('data-appticket-event'));
        });
      }
    });
  }

  function mountAll() {
    document.querySelectorAll('#appticket-widget, [data-appticket-widget]').forEach(mountInline);
    mountButtons();
  }

  window.addEventListener('message', function (event) {
    if (!event.data || event.data.type !== 'appticket-widget-height') return;
    document.querySelectorAll('iframe[title="Продажа билетов"]').forEach(function (frame) {
      if (frame.contentWindow === event.source && event.data.height) {
        frame.style.height = Math.max(480, Math.min(3200, Number(event.data.height) + 8)) + 'px';
      }
    });
  });

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', mountAll);
  } else {
    mountAll();
  }
})();
