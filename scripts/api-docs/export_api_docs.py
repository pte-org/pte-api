#!/usr/bin/env python3
"""Regenerate the API documentation from the controllers: openapi.json + one offline api-docs.html.

    python scripts/api-docs/export_api_docs.py [--skip-build] [--out DIR]   (default out: pte-api/docs/api)

What it does (nothing touches your running app, data or queues):
  1. mvnw package of the app jar (skip with --skip-build if the jar is current);
  2. creates, if missing, database pte_apidocs in the pte-postgres container and vhost "apidocs" in pte-rabbitmq;
  3. starts a throwaway container "pte-apidocs" (same image and network as the compose app, port 8092,
     Redis db 5, Hibernate-created empty schema);
  4. downloads /api/v1/api-docs and the Swagger UI files, builds api-docs.html, removes the container.

Needs: Docker with the local compose infra up (pte-postgres, pte-rabbitmq, redis), Java 21 for the build, Python 3.
Secrets are read from .env at run time; nothing is printed or written.
"""
import argparse
import pathlib
import subprocess
import sys
import time
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[2]  # pte-api/
HERE = pathlib.Path(__file__).resolve().parent
NAME = "pte-apidocs"
PORT = 8092


def run(cmd, **kw):
    return subprocess.run(cmd, cwd=ROOT, text=True, capture_output=True, **kw)


def read_env(path):
    """KEY=value lines; a value may be double-quoted over several lines (PEM keys)."""
    env, lines, i = {}, path.read_text(encoding="utf-8").splitlines(), 0
    while i < len(lines):
        line = lines[i]
        i += 1
        if not line.strip() or line.lstrip().startswith("#") or "=" not in line:
            continue
        key, val = line.split("=", 1)
        if val.startswith('"') and not (len(val) > 1 and val.endswith('"')):
            parts = [val[1:]]
            while i < len(lines):
                nxt = lines[i]
                i += 1
                if nxt.endswith('"'):
                    parts.append(nxt[:-1])
                    break
                parts.append(nxt)
            val = "\n".join(parts)
        else:
            val = val.strip('"')
        env[key.strip()] = val
    return env


def need(proc, what):
    if proc.returncode != 0:
        sys.exit(f"{what} failed:\n{(proc.stderr or proc.stdout)[-1500:]}")
    return proc.stdout.strip()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--skip-build", action="store_true")
    ap.add_argument("--out", default=str(ROOT / "docs" / "api"))
    args = ap.parse_args()
    out = pathlib.Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    env = read_env(ROOT / ".env")
    db_user, db_pass = env["APP_DB_USER"], env["APP_DB_PASSWORD"]

    if not args.skip_build:
        mvnw = str(ROOT / ("mvnw.cmd" if sys.platform == "win32" else "mvnw"))
        need(run([mvnw, "-q", "-pl", "app", "-am", "-DskipTests", "package"]), "Maven build")
    jar = ROOT / "app" / "target" / "app-0.0.1-SNAPSHOT.jar"
    if not jar.exists():
        sys.exit(f"{jar} not found; run without --skip-build")

    # Isolated resources, created once.
    has_db = need(run(["docker", "exec", "pte-postgres", "psql", "-U", db_user, "-d", "postgres", "-tAc",
                       "SELECT 1 FROM pg_database WHERE datname='pte_apidocs'"]), "psql")
    if has_db != "1":
        need(run(["docker", "exec", "pte-postgres", "psql", "-U", db_user, "-d", "postgres", "-c",
                  "CREATE DATABASE pte_apidocs"]), "create database")
    run(["docker", "exec", "pte-rabbitmq", "rabbitmqctl", "add_vhost", "apidocs"])
    run(["docker", "exec", "pte-rabbitmq", "rabbitmqctl", "set_permissions", "-p", "apidocs",
         env["RABBITMQ_USER"], ".*", ".*", ".*"])

    # Same image and network as the compose app.
    image = need(run(["docker", "inspect", "-f", "{{.Config.Image}}", "pte-platform-app-1"]), "find app image")
    network = need(run(["docker", "inspect", "-f", "{{range $k,$v := .NetworkSettings.Networks}}{{$k}}{{end}}",
                        "pte-postgres"]), "find network")

    run(["docker", "rm", "-f", NAME])
    e = {
        "APP_PORT": str(PORT), "SPRING_PROFILES_ACTIVE": "local-schema", "SWAGGER_ENABLED": "true", "PRACTICE_WEB_ENABLED": "true", "PRACTICE_STRICT_ENTITLEMENT_ENABLED": "true", "CHAT_AI_ENABLED": "true", 
        "SPRING_SQL_INIT_MODE": "never",  # the dev seed is not needed to describe the API
        "QUESTION_GEN_ENABLED": "true", "AI_GATEWAY_BASE_URL": "http://localhost:9", "AI_GATEWAY_API_KEY": "docs",
        "ATTEMPT_ENCRYPTION_PRIVATE_KEY_PEM": env.get("ATTEMPT_ENCRYPTION_PRIVATE_KEY_PEM", ""),
        "ATTEMPT_ENCRYPTION_PUBLIC_KEY_PEM": env.get("ATTEMPT_ENCRYPTION_PUBLIC_KEY_PEM", ""),
        "APP_DB_URL": "jdbc:postgresql://postgres:5432/pte_apidocs", "APP_DB_USER": db_user, "APP_DB_PASSWORD": db_pass,
        "REDIS_HOST": "redis", "SPRING_DATA_REDIS_DATABASE": "5",
        "RABBITMQ_HOST": "rabbitmq", "SPRING_RABBITMQ_VIRTUAL_HOST": "apidocs",
        "RABBITMQ_USER": env["RABBITMQ_USER"], "RABBITMQ_PASSWORD": env["RABBITMQ_PASSWORD"],
        "PAYOS_CLIENT_ID": "docs", "PAYOS_API_KEY": "docs", "PAYOS_CHECKSUM_KEY": "docs",
        "PAYOS_RETURN_URL": "http://localhost/r", "PAYOS_CANCEL_URL": "http://localhost/c",
    }
    cmd = ["docker", "run", "-d", "--name", NAME, "--network", network, "-p", f"{PORT}:{PORT}",
           "-v", f"{jar}:/tmp/docs-app.jar:ro"]
    for k, v in e.items():
        cmd += ["-e", f"{k}={v}"]
    cmd += ["--entrypoint", "java", image, "-jar", "/tmp/docs-app.jar"]
    need(run(cmd), "start container")

    base = f"http://localhost:{PORT}"
    try:
        for _ in range(90):
            try:
                with urllib.request.urlopen(base + "/api/v1/api-docs", timeout=3) as r:
                    if r.status == 200:
                        break
            except Exception:
                pass
            state = run(["docker", "inspect", "-f", "{{.State.Running}}", NAME]).stdout.strip()
            if state != "true":
                logs = run(["docker", "logs", NAME])
                lines = (logs.stdout + logs.stderr).splitlines()
                causes = [ln[:500] for ln in lines if "Caused by" in ln or "APPLICATION FAILED" in ln][-4:]
                sys.exit("app stopped. Cause:\n" + "\n".join(causes or lines[-25:]))
            time.sleep(4)
        else:
            sys.exit("timed out waiting for /api/v1/api-docs")

        assets = out / "_assets"
        assets.mkdir(exist_ok=True)
        for f in ("swagger-ui-bundle.js", "swagger-ui.css"):
            urllib.request.urlretrieve(f"{base}/api/v1/swagger-ui/{f}", assets / f)
        urllib.request.urlretrieve(base + "/api/v1/api-docs", out / "openapi.json")
    finally:
        run(["docker", "rm", "-f", NAME])

    need(run([sys.executable, str(HERE / "build_offline_html.py"), str(out / "openapi.json"), str(assets),
              str(out / "api-docs.html")]), "build html")
    for f in assets.iterdir():
        f.unlink()
    assets.rmdir()
    print(f"done -> {out / 'api-docs.html'}")


if __name__ == "__main__":
    main()
