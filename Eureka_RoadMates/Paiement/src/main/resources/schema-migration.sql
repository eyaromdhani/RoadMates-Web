-- Execute apres Hibernate (spring.jpa.defer-datasource-initialization=true).
-- Hibernate cree un CHECK sur les colonnes enum lors de la creation de la table, mais
-- ddl-auto=update ne le met jamais a jour : les nouveaux statuts (HELD, RELEASED,
-- PARTIALLY_REFUNDED, FAILED) et types (PAYOUT, TOPUP, REWARD_CREDIT) seraient refuses
-- par une base deja existante. La validation reste assuree par les enums Java.
ALTER TABLE IF EXISTS payments DROP CONSTRAINT IF EXISTS payments_status_check;
ALTER TABLE IF EXISTS wallet_transactions DROP CONSTRAINT IF EXISTS wallet_transactions_type_check;
