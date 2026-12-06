#!/usr/bin/env python3
"""Pack an OpenAPI spec and Swagger UI into ONE html file that opens offline (no server, no network).

usage: build_offline_html.py SPEC.json SWAGGER_UI_DIR OUT.html

SWAGGER_UI_DIR holds swagger-ui-bundle.js and swagger-ui.css (export-api-docs.ps1 downloads them
from the running app, so the page always matches the springdoc version in pom.xml).
"""
import json
import pathlib
import re
import sys

spec_path, assets, out = (pathlib.Path(a) for a in sys.argv[1:4])
spec = json.loads(spec_path.read_text(encoding="utf-8"))
css = (assets / "swagger-ui.css").read_text(encoding="utf-8")
js = (assets / "swagger-ui-bundle.js").read_text(encoding="utf-8")


def safe_js(text):
    # HTML's "script data double escaped" rule: a "<!--" followed by "<script" inside a script makes the next
    # "</script>" NOT end it. Editors (and some parsers) trip on that, and the swagger bundle contains both
    # (highlight.js grammars). In JS, backslash-x21 is "!" and backslash-x73 is "s" (same string or regex),
    # but to the HTML parser the text no longer spells "<!--" or "<script".
    text = text.replace("<!--", "<\\x21--")
    text = re.sub(r"<(s)cript", lambda m: "<\\x73cript", text, flags=re.IGNORECASE)
    return safe(text)


def safe(text):
    # Only a literal "</script" (or "</style") can end an inline block early. "<\/script" means the same
    # thing inside a JS string, JS regex, JSON string or CSS comment, and leaves other "</" (regexes) alone.
    return re.sub(r"</(script|style)", r"<\\/\1", text, flags=re.IGNORECASE)


title = spec.get("info", {}).get("title", "API")
html = f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{title} - API documentation</title>
<style>{safe(css)}</style>
<style>body{{margin:0}} .swagger-ui .topbar{{display:none}} .swagger-ui .info .link{{display:none}}</style>
</head>
<body>
<div id="swagger-ui"></div>
<script id="spec" type="application/json">{safe(json.dumps(spec, ensure_ascii=False))}</script>
<script>{safe_js(js)}</script>
<script>
window.onload = function () {{
  window.ui = SwaggerUIBundle({{
    dom_id: '#swagger-ui',
    deepLinking: true,
    docExpansion: 'none',
    filter: true,
    tagsSorter: 'alpha',
    operationsSorter: 'method',
    defaultModelsExpandDepth: -1,
    persistAuthorization: true,
    // Opened from a file there is no backend, so Try it out stays off.
    supportedSubmitMethods: location.protocol === 'file:' ? [] : ['get', 'post', 'put', 'patch', 'delete'],
    validatorUrl: null
  }});
  // Load the spec under a made-up address. With spec: {{...}} (or a blob URL) Swagger UI resolves internal
  // $refs ("#/components/schemas/X") against this html file's own address and fails when opened from file://.
  window.ui.specActions.updateUrl('http://openapi.local/openapi.json');
  window.ui.specActions.updateSpec(document.getElementById('spec').textContent);
}};
</script>
</body>
</html>
"""
out.write_text(html, encoding="utf-8")
print(f"wrote {out} ({out.stat().st_size // 1024} KB, {len(spec.get('paths', {}))} paths)")
