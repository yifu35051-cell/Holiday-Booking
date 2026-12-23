# Alibaba Cloud ECS Deployment Guide (Holiday Booking)

This directory contains the **ECS-specific** Docker Compose stack, HTTPS Nginx configuration, and operational procedures, kept strictly separate from local development (`config/compose.yaml`).

## Security Controls Built In
- **HTTPS-only application access:** Nginx terminates TLS 1.2/1.3, redirects HTTP to HTTPS, sends HSTS and strict security headers, and sets `X-Forwarded-Proto: https`.
- **Secure session cookies:** `SESSION_COOKIE_SECURE=true` and `FORWARD_HEADERS_STRATEGY=framework`.
- **Private service isolation:** `mysql`, `backend`, and `wiremock` run on `holiday-internal` with zero published host ports.
- **Edge blocking:** `/api/v1/payment-callbacks/wiremock`, `/api/v1/payment-callbacks/alipay`, `/__admin/`, `/swagger-ui`, `/v3/api-docs`, and `/actuator/` return `404` at Nginx.
- **Fail-closed SMTP:** Defaults to `EMAIL_MODE=log`. When switching to `EMAIL_MODE=smtp`, `MAIL_ALLOWLIST_REQUIRED=true` prevents startup or delivery unless `MAIL_RECIPIENT_ALLOWLIST` is explicitly configured.
- **Container hardening:** Non-root containers, `read_only: true`, `cap_drop: ALL`, `no-new-privileges:true`, CPU/memory limits, and `json-file` log rotation.

## 1. Staging (This Device Only — Default)
By default, `ECS_BIND_ADDR=127.0.0.1` binds Nginx only to ECS loopback (`127.0.0.1:8443`).
1. Copy `ecs.env.example` to `config/ecs/ecs.env` (`chmod 600`) and populate strong random secrets.
2. Place TLS certificate files at `config/ecs/certs/server.crt` and `config/ecs/certs/server.key` (`chmod 644` / `640` readable by Nginx UID 101).
3. Build and start:
   ```bash
   docker compose --env-file config/ecs/ecs.env -f config/ecs/compose.ecs.yaml up -d --build
   ```
4. Preview privately from your workstation via SSH tunnel:
   ```bash
   ssh -L 8443:127.0.0.1:8443 holiday-booking-ecs
   ```
   Open `https://localhost:8443`.

## 2. Backup & Restore (MySQL)
- **Backup:**
  ```bash
  source config/ecs/ecs.env
  docker compose --env-file config/ecs/ecs.env -f config/ecs/compose.ecs.yaml exec -T mysql \
    mysqldump --single-transaction --routines --triggers -u holiday_booking -p"$MYSQL_PASSWORD" holiday_booking \
    | gzip > "backup-$(date -u +%Y%m%dT%H%M%SZ).sql.gz"
  ```
- **Restore:**
  ```bash
  source config/ecs/ecs.env
  gunzip -c backup-YYYYMMDDTHHMMSSZ.sql.gz | docker compose --env-file config/ecs/ecs.env -f config/ecs/compose.ecs.yaml exec -T mysql \
    mysql -u holiday_booking -p"$MYSQL_PASSWORD" holiday_booking
  ```

## 3. Public Internet Release (Security Gate)
Before setting `ECS_BIND_ADDR=0.0.0.0`, `ECS_HTTPS_PORT=443`, `ECS_HTTP_PORT=80` and opening ports `80`/`443` in Alibaba Cloud Security Group:
- Replace the staging self-signed certificate with a CA-signed IP TLS certificate (e.g., Let's Encrypt short-lived IP cert or ZeroSSL).
- Verify `MAIL_ALLOWLIST_REQUIRED=true` and `MAIL_RECIPIENT_ALLOWLIST` if `EMAIL_MODE=smtp`.
- Keep SSH (TCP 22) restricted to trusted IP `/32` addresses only.
- Clear `BOOTSTRAP_ADMIN_PASSWORD` from `ecs.env` after the admin account is created and password verified.
