package com.dynamicframe.data.pairing

/**
 * Página que se abre en el navegador del móvil: código de 6 cifras, elegir fotos
 * o vídeos y subirlos uno a uno con barra de progreso. Sin librerías ni recursos externos.
 */
internal object PhonePairingPage {

    val HTML: String = """
<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Enviar fotos al marco</title>
<style>
  :root { color-scheme: dark; }
  body { margin: 0; font-family: system-ui, -apple-system, Roboto, sans-serif; background: #15121c; color: #f2eef8; }
  main { max-width: 480px; margin: 0 auto; padding: 24px 20px 40px; }
  h1 { font-size: 22px; margin: 0 0 4px; }
  p.sub { margin: 0 0 24px; color: #b9b0c9; font-size: 15px; line-height: 1.4; }
  label { display: block; font-size: 14px; color: #b9b0c9; margin-bottom: 8px; }
  input.code { width: 100%; box-sizing: border-box; font-size: 32px; letter-spacing: 10px; text-align: center;
    padding: 14px; border-radius: 14px; border: 2px solid #4a3f5e; background: #221d2c; color: #fff; }
  input.code:focus { outline: none; border-color: #9b7bff; }
  button, .pick { display: block; width: 100%; box-sizing: border-box; margin-top: 16px; padding: 16px; font-size: 17px;
    font-weight: 600; border: 0; border-radius: 14px; background: #7c4dff; color: #fff; text-align: center; cursor: pointer; }
  button:disabled { background: #4a3f5e; color: #9d94ad; }
  .pick { background: #2b2438; border: 2px dashed #6b5a8a; }
  #files { display: none; }
  .msg { margin-top: 14px; font-size: 15px; min-height: 22px; }
  .err { color: #ff9a8a; } .ok { color: #8be0a4; }
  ul { list-style: none; padding: 0; margin: 18px 0 0; }
  li { background: #221d2c; border-radius: 12px; padding: 10px 12px; margin-bottom: 8px; font-size: 14px; }
  .bar { height: 6px; background: #3a3247; border-radius: 3px; margin-top: 8px; overflow: hidden; }
  .bar > span { display: block; height: 100%; width: 0; background: #9b7bff; }
  .hidden { display: none; }
</style>
</head>
<body>
<main>
  <h1>Enviar fotos al marco</h1>
  <p class="sub">Escribe el código que aparece en la pantalla del marco y elige las fotos o vídeos.</p>

  <section id="step-code">
    <label for="code">Código de 6 cifras</label>
    <input id="code" class="code" inputmode="numeric" autocomplete="one-time-code" maxlength="6" placeholder="······">
    <button id="check">Continuar</button>
    <div id="code-msg" class="msg"></div>
  </section>

  <section id="step-files" class="hidden">
    <label class="pick" for="files">Elegir fotos o vídeos</label>
    <input id="files" type="file" multiple accept="image/*,video/*">
    <button id="send" disabled>Enviar</button>
    <div id="send-msg" class="msg"></div>
    <ul id="list"></ul>
  </section>
</main>
<script>
  var code = "";
  var codeInput = document.getElementById("code");
  var codeMsg = document.getElementById("code-msg");
  var filesInput = document.getElementById("files");
  var sendBtn = document.getElementById("send");
  var sendMsg = document.getElementById("send-msg");
  var list = document.getElementById("list");

  function show(el, text, cls) { el.textContent = text; el.className = "msg " + (cls || ""); }

  document.getElementById("check").onclick = function () {
    var typed = codeInput.value.replace(/\D/g, "");
    if (typed.length !== 6) { show(codeMsg, "El código tiene 6 cifras.", "err"); return; }
    var xhr = new XMLHttpRequest();
    xhr.open("POST", "/check");
    xhr.setRequestHeader("X-Pair-Code", typed);
    xhr.onload = function () {
      if (xhr.status === 200) {
        code = typed;
        document.getElementById("step-code").classList.add("hidden");
        document.getElementById("step-files").classList.remove("hidden");
      } else {
        show(codeMsg, xhr.responseText || "Código incorrecto.", "err");
      }
    };
    xhr.onerror = function () { show(codeMsg, "No se puede conectar con el marco. ¿Está en la misma wifi?", "err"); };
    xhr.send();
  };

  filesInput.onchange = function () {
    var n = filesInput.files.length;
    sendBtn.disabled = n === 0;
    show(sendMsg, n === 0 ? "" : (n === 1 ? "1 archivo elegido" : n + " archivos elegidos"));
  };

  sendBtn.onclick = function () {
    var files = Array.prototype.slice.call(filesInput.files);
    if (files.length === 0) return;
    sendBtn.disabled = true;
    var done = 0, failed = 0;
    function next(i) {
      if (i >= files.length) {
        show(sendMsg, failed === 0 ? ("Listo: " + done + " enviados al marco.") : (done + " enviados, " + failed + " con error."), failed === 0 ? "ok" : "err");
        filesInput.value = "";
        return;
      }
      var f = files[i];
      var li = document.createElement("li");
      li.textContent = f.name;
      var bar = document.createElement("div"); bar.className = "bar";
      var fill = document.createElement("span"); bar.appendChild(fill); li.appendChild(bar);
      list.insertBefore(li, list.firstChild);
      var xhr = new XMLHttpRequest();
      xhr.open("POST", "/upload");
      xhr.setRequestHeader("X-Pair-Code", code);
      xhr.setRequestHeader("X-File-Name", encodeURIComponent(f.name));
      xhr.upload.onprogress = function (e) { if (e.lengthComputable) fill.style.width = Math.round(e.loaded * 100 / e.total) + "%"; };
      xhr.onload = function () {
        if (xhr.status === 200) { done++; fill.style.width = "100%"; li.appendChild(document.createTextNode(" ✓")); }
        else { failed++; li.className = "err"; li.appendChild(document.createTextNode(" — " + (xhr.responseText || "error"))); }
        next(i + 1);
      };
      xhr.onerror = function () { failed++; li.className = "err"; li.appendChild(document.createTextNode(" — sin conexión")); next(i + 1); };
      show(sendMsg, "Enviando " + (i + 1) + " de " + files.length + "…");
      xhr.send(f);
    }
    next(0);
  };
</script>
</body>
</html>
""".trimIndent()
}
