-- =============================================================================
-- MODELO DE BASE DE DATOS: PLATAFORMA DE SUBASTAS EN TIEMPO REAL (PostgreSQL)
-- =============================================================================

-- 1. CREACIÓN DE LA BASE DE DATOS (Ejecutar conectado a 'postgres')
 CREATE DATABASE subastas_tiempo_real
     WITH
     ENCODING = 'UTF8'
     TEMPLATE = template0;

-- =============================================================================
-- 2. CREACIÓN DE TABLAS, RESTRICCIONES E ÍNDICES
-- (Ejecutar en el Query Tool conectado a 'subastas_tiempo_real')
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. USERS
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    balance DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (balance >= 0.00),
    rating_avg DECIMAL(3, 2) NOT NULL DEFAULT 0.00 CHECK (rating_avg >= 0.00 AND rating_avg <= 5.00),
    is_verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 2. CATEGORIES (soporta subcategorías con parent_id recursivo)
CREATE TABLE categories (
    id SERIAL PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE,
    parent_id INT NULL REFERENCES categories(id) ON DELETE SET NULL
);

-- 3. AUCTIONS
CREATE TABLE auctions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    seller_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    category_id INT NOT NULL REFERENCES categories(id) ON DELETE RESTRICT,
    winner_id UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    title VARCHAR(150) NOT NULL,
    description TEXT NOT NULL,
    condition VARCHAR(20) NOT NULL CHECK (condition IN ('new', 'used', 'refurbished')),
    starting_price DECIMAL(12, 2) NOT NULL CHECK (starting_price > 0.00),
    reserve_price DECIMAL(12, 2) NULL CHECK (reserve_price IS NULL OR reserve_price >= starting_price),
    buy_now_price DECIMAL(12, 2) NULL CHECK (buy_now_price IS NULL OR buy_now_price >= starting_price),
    min_increment DECIMAL(12, 2) NOT NULL DEFAULT 1.00 CHECK (min_increment > 0.00),
    current_price DECIMAL(12, 2) NOT NULL CHECK (current_price >= starting_price),
    starts_at TIMESTAMP NOT NULL,
    ends_at TIMESTAMP NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'scheduled'
        CHECK (status IN ('draft', 'scheduled', 'active', 'ended_no_bids', 'ended_reserve_not_met', 'completed', 'cancelled')),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_auction_dates CHECK (ends_at > starts_at),
    CONSTRAINT chk_seller_not_winner CHECK (winner_id IS NULL OR winner_id <> seller_id)
);

-- 4. AUCTION_IMAGES
CREATE TABLE auction_images (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    auction_id UUID NOT NULL REFERENCES auctions(id) ON DELETE CASCADE,
    image_url TEXT NOT NULL,
    sort_order INT NOT NULL DEFAULT 1 CHECK (sort_order >= 1)
);

-- 5. BIDS
CREATE TABLE bids (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    auction_id UUID NOT NULL REFERENCES auctions(id) ON DELETE CASCADE,
    bidder_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    amount DECIMAL(12, 2) NOT NULL CHECK (amount > 0.00),
    is_winning BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 6. AUTOBIDS (puja automática / proxy)
CREATE TABLE autobids (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    auction_id UUID NOT NULL REFERENCES auctions(id) ON DELETE CASCADE,
    bidder_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    max_amount DECIMAL(12, 2) NOT NULL CHECK (max_amount > 0.00),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_autobid_user_auction UNIQUE (auction_id, bidder_id)
);

-- 7. WATCHLIST (seguimiento / favoritos)
CREATE TABLE watchlist (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    auction_id UUID NOT NULL REFERENCES auctions(id) ON DELETE CASCADE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, auction_id)
);

-- 8. NOTIFICATIONS
CREATE TABLE notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    auction_id UUID NULL REFERENCES auctions(id) ON DELETE CASCADE,
    type VARCHAR(30) NOT NULL CHECK (type IN ('outbid', 'won', 'ending_soon', 'auction_closed', 'payment_update', 'system')),
    message TEXT NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 9. PAYMENTS_TRANSACTIONS
CREATE TABLE payments_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    auction_id UUID NOT NULL REFERENCES auctions(id) ON DELETE RESTRICT,
    payer_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    amount DECIMAL(12, 2) NOT NULL CHECK (amount > 0.00),
    fee_amount DECIMAL(12, 2) NOT NULL DEFAULT 0.00 CHECK (fee_amount >= 0.00),
    payment_method VARCHAR(50) NOT NULL,
    transaction_status VARCHAR(20) NOT NULL DEFAULT 'pending'
        CHECK (transaction_status IN ('pending', 'completed', 'failed', 'refunded')),
    transaction_reference VARCHAR(100) NULL UNIQUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 10. AUCTION_STATUS_HISTORY
CREATE TABLE auction_status_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    auction_id UUID NOT NULL REFERENCES auctions(id) ON DELETE CASCADE,
    changed_by_user_id UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    previous_status VARCHAR(30) NULL,
    new_status VARCHAR(30) NOT NULL,
    notes TEXT NULL,
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =============================================================================
-- 3. ÍNDICES RECOMENDADOS
-- =============================================================================
CREATE INDEX idx_auctions_status_ends_at ON auctions(status, ends_at);
CREATE INDEX idx_auctions_seller_id ON auctions(seller_id);
CREATE INDEX idx_auctions_category_id ON auctions(category_id);
CREATE INDEX idx_auction_images_auction_order ON auction_images(auction_id, sort_order);
CREATE INDEX idx_bids_auction_created ON bids(auction_id, created_at DESC);
CREATE INDEX idx_bids_auction_amount ON bids(auction_id, amount DESC);
CREATE INDEX idx_bids_bidder_id ON bids(bidder_id);
CREATE INDEX idx_watchlist_user_created ON watchlist(user_id, created_at DESC);
CREATE INDEX idx_notifications_user_unread ON notifications(user_id, is_read, created_at DESC);
CREATE INDEX idx_payments_auction_id ON payments_transactions(auction_id);
CREATE INDEX idx_payments_payer_id ON payments_transactions(payer_id);
CREATE INDEX idx_status_history_auction_changed ON auction_status_history(auction_id, changed_at DESC);
