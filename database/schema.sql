CREATE DATABASE IF NOT EXISTS bt_websocket
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE bt_websocket;

CREATE TABLE IF NOT EXISTS roles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(30) NOT NULL UNIQUE
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS users (
    id INT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(150) NULL,
    username VARCHAR(50) NOT NULL UNIQUE,
    fullname VARCHAR(120) NULL,
    password VARCHAR(255) NOT NULL,
    avatar VARCHAR(500) NULL,
    roleid INT NOT NULL DEFAULT 5,
    role_id BIGINT NULL,
    phone VARCHAR(20) NULL,
    createdDate DATE NULL,
    created_at DATETIME NULL DEFAULT CURRENT_TIMESTAMP,
    status INT NOT NULL DEFAULT 1,
    CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES roles(id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS Category (
    cate_id INT AUTO_INCREMENT PRIMARY KEY,
    cate_name VARCHAR(255) NOT NULL,
    icons VARCHAR(255) NULL
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS products (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    description VARCHAR(2000) NULL,
    price DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    quantity INT NOT NULL DEFAULT 0,
    images VARCHAR(500) NULL,
    status INT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    user_id INT NOT NULL,
    category_id INT NULL,
    CONSTRAINT fk_products_user FOREIGN KEY (user_id)
        REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_products_category FOREIGN KEY (category_id)
        REFERENCES Category(cate_id) ON DELETE SET NULL,
    INDEX idx_products_user (user_id),
    INDEX idx_products_category (category_id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS remember_tokens (
    token_hash CHAR(64) PRIMARY KEY,
    user_id INT NOT NULL,
    expires_at DATETIME NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_remember_tokens_user FOREIGN KEY (user_id)
        REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_remember_tokens_expiry (expires_at),
    INDEX idx_remember_tokens_user (user_id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS otp_tokens (
    id INT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(100) NOT NULL,
    otp_code VARCHAR(10) NOT NULL,
    otp_type VARCHAR(20) NOT NULL,
    expires_at DATETIME NOT NULL,
    is_used BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_otp_email_type (email, otp_type),
    INDEX idx_otp_expiry (expires_at)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS Videos (
    video_id INT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    poster VARCHAR(255) NULL,
    video_path VARCHAR(500) NULL,
    description VARCHAR(2000) NULL,
    views INT NOT NULL DEFAULT 0,
    active INT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    user_id INT NOT NULL,
    CONSTRAINT fk_videos_user FOREIGN KEY (user_id)
        REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_videos_user (user_id),
    INDEX idx_videos_created (created_at)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS support_conversations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_code VARCHAR(32) NOT NULL UNIQUE,
    customer_id INT NULL,
    customer_name VARCHAR(120) NOT NULL,
    customer_email VARCHAR(150) NULL,
    guest_token VARCHAR(64) NULL,
    agent_id INT NULL,
    topic VARCHAR(80) NOT NULL DEFAULT 'Hỗ trợ chung',
    subject VARCHAR(200) NULL,
    product_id BIGINT NULL,
    product_name VARCHAR(200) NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    unread_for_agent INT NOT NULL DEFAULT 0,
    unread_for_customer INT NOT NULL DEFAULT 0,
    last_message_preview VARCHAR(255) NULL,
    last_message_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_support_conv_customer FOREIGN KEY (customer_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_support_conv_agent FOREIGN KEY (agent_id) REFERENCES users(id) ON DELETE SET NULL,
    INDEX idx_support_conv_customer (customer_id),
    INDEX idx_support_conv_guest (guest_token),
    INDEX idx_support_conv_status_last (status, last_message_at)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS support_messages (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    sender_user_id INT NULL,
    sender_role VARCHAR(20) NOT NULL,
    sender_name VARCHAR(120) NOT NULL,
    sender_avatar VARCHAR(500) NULL,
    message_type VARCHAR(24) NOT NULL DEFAULT 'CHAT',
    content VARCHAR(2000) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_support_msg_conv FOREIGN KEY (conversation_id) REFERENCES support_conversations(id) ON DELETE CASCADE,
    CONSTRAINT fk_support_msg_user FOREIGN KEY (sender_user_id) REFERENCES users(id) ON DELETE SET NULL,
    INDEX idx_support_msg_conv_created (conversation_id, created_at)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
