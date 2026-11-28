-- Platform setting for pending order TTL (in minutes). Default is 1440 minutes (24 hours).
-- Reading a missing setting inside a transaction marks that transaction for rollback, so we seed it here.

INSERT INTO platform_settings (public_id, created_at, updated_at, deleted, setting_key, value, description)
SELECT gen_random_uuid(), now(), now(), false, 'order_pending_ttl_minutes', '1440',
       'Minutes an unpaid order stays pending before the expiry job cancels it (default 1440 = 24 hours); checked against every pending order on each run'
WHERE NOT EXISTS (SELECT 1 FROM platform_settings WHERE setting_key = 'order_pending_ttl_minutes');
