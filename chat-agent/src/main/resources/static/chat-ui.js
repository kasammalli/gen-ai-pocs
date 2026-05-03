(function () {
  const STORAGE_ORDER = "chat-ui.orderId";
  const STORAGE_BASE = "chat-ui.apiBase";

  const thread = document.getElementById("thread");
  const orderIdEl = document.getElementById("orderId");
  const apiBaseEl = document.getElementById("apiBase");
  const messageEl = document.getElementById("message");
  const sendBtn = document.getElementById("send");
  const statusEl = document.getElementById("status");
  const toast = document.getElementById("toast");
  const saveSettings = document.getElementById("saveSettings");

  function load() {
    orderIdEl.value = localStorage.getItem(STORAGE_ORDER) || "";
    apiBaseEl.value = localStorage.getItem(STORAGE_BASE) || "";
  }

  function baseUrl() {
    const raw = apiBaseEl.value.trim();
    if (raw) {
      return raw.replace(/\/$/, "");
    }
    return window.location.origin;
  }

  function appendBubble(role, text, variant) {
    const wrap = document.createElement("div");
    wrap.className = "msg " + variant;
    const r = document.createElement("div");
    r.className = "role";
    r.textContent = role;
    const body = document.createElement("div");
    body.textContent = text;
    wrap.appendChild(r);
    wrap.appendChild(body);
    thread.appendChild(wrap);
    thread.scrollTop = thread.scrollHeight;
  }

  function ensureEmptyCleared() {
    const empty = thread.querySelector(".empty");
    if (empty) {
      empty.remove();
    }
  }

  function showEmpty() {
    if (thread.children.length === 0) {
      const p = document.createElement("div");
      p.className = "empty";
      p.textContent = "Messages appear here. Set an order id, then send a message.";
      thread.appendChild(p);
    }
  }

  function showToast(msg) {
    toast.textContent = msg;
    toast.hidden = false;
    clearTimeout(showToast._t);
    showToast._t = setTimeout(function () {
      toast.hidden = true;
    }, 4500);
  }

  async function send() {
    const orderId = orderIdEl.value.trim();
    if (!orderId) {
      showToast("Enter an order id.");
      orderIdEl.focus();
      return;
    }
    const message = messageEl.value;
    ensureEmptyCleared();
    appendBubble("You", message || "(empty message)", "user");

    sendBtn.disabled = true;
    statusEl.textContent = "Sending…";

    try {
      const res = await fetch(baseUrl() + "/api/chat", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ orderId: orderId, message: message }),
      });
      const text = await res.text();
      let data;
      try {
        data = JSON.parse(text);
      } catch (_) {
        throw new Error(res.status + " " + res.statusText + " — " + text.slice(0, 200));
      }
      if (!res.ok) {
        throw new Error(data.message || data.error || res.status + " " + res.statusText);
      }

      if (data.waiting) {
        const parts = [];
        if (data.prompt) {
          parts.push(data.prompt);
        }
        if (data.assistantMessage) {
          parts.push(data.assistantMessage);
        }
        appendBubble("Agent (waiting for you)", parts.join("\n\n") || "Waiting for your reply.", "waiting");
      } else {
        appendBubble("Agent", data.assistantMessage || "(no text)", "assistant");
      }
      messageEl.value = "";
      messageEl.focus();
      statusEl.textContent = "";
    } catch (e) {
      statusEl.textContent = "";
      showToast(e.message || String(e));
      appendBubble("Error", e.message || String(e), "assistant");
    } finally {
      sendBtn.disabled = false;
    }
  }

  saveSettings.addEventListener("click", function () {
    localStorage.setItem(STORAGE_ORDER, orderIdEl.value.trim());
    localStorage.setItem(STORAGE_BASE, apiBaseEl.value.trim());
    statusEl.textContent = "Session saved.";
    setTimeout(function () {
      if (statusEl.textContent === "Session saved.") {
        statusEl.textContent = "";
      }
    }, 2000);
  });

  sendBtn.addEventListener("click", send);
  messageEl.addEventListener("keydown", function (ev) {
    if (ev.key === "Enter" && (ev.metaKey || ev.ctrlKey)) {
      ev.preventDefault();
      send();
    }
  });

  load();
  showEmpty();
})();
