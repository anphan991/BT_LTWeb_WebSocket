-- script sql server tham khao cho bt_websocket
IF DB_ID(N'bt_websocket') IS NULL
    CREATE DATABASE bt_websocket;
GO
USE bt_websocket;
GO

IF OBJECT_ID(N'roles', N'U') IS NULL
CREATE TABLE roles (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    name NVARCHAR(30) NOT NULL UNIQUE
);
GO

IF OBJECT_ID(N'users', N'U') IS NULL
CREATE TABLE users (
    id INT IDENTITY(1,1) PRIMARY KEY,
    email NVARCHAR(150) NULL,
    username NVARCHAR(50) NOT NULL UNIQUE,
    fullname NVARCHAR(120) NULL,
    password NVARCHAR(255) NOT NULL,
    avatar NVARCHAR(500) NULL,
    roleid INT NOT NULL DEFAULT 5,
    role_id BIGINT NULL REFERENCES roles(id),
    phone NVARCHAR(20) NULL,
    createdDate DATE NULL,
    created_at DATETIME2 NULL DEFAULT SYSDATETIME(),
    status INT NOT NULL DEFAULT 1
);
GO

IF OBJECT_ID(N'Category', N'U') IS NULL
CREATE TABLE Category (
    cate_id INT IDENTITY(1,1) PRIMARY KEY,
    cate_name NVARCHAR(255) NOT NULL,
    icons NVARCHAR(255) NULL
);
GO

IF OBJECT_ID(N'products', N'U') IS NULL
CREATE TABLE products (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    name NVARCHAR(200) NOT NULL,
    description NVARCHAR(2000) NULL,
    price DECIMAL(15, 2) NOT NULL DEFAULT 0,
    quantity INT NOT NULL DEFAULT 0,
    images NVARCHAR(500) NULL,
    status INT NOT NULL DEFAULT 1,
    created_at DATETIME2 NOT NULL DEFAULT SYSDATETIME(),
    user_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category_id INT NULL REFERENCES Category(cate_id) ON DELETE SET NULL
);
GO

IF OBJECT_ID(N'support_conversations', N'U') IS NULL
CREATE TABLE support_conversations (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    room_code NVARCHAR(32) NOT NULL UNIQUE,
    customer_id INT NULL REFERENCES users(id) ON DELETE SET NULL,
    customer_name NVARCHAR(120) NOT NULL,
    customer_email NVARCHAR(150) NULL,
    guest_token NVARCHAR(64) NULL,
    agent_id INT NULL REFERENCES users(id) ON DELETE SET NULL,
    topic NVARCHAR(80) NOT NULL DEFAULT N'Hỗ trợ chung',
    subject NVARCHAR(200) NULL,
    product_id BIGINT NULL,
    product_name NVARCHAR(200) NULL,
    status NVARCHAR(24) NOT NULL DEFAULT N'OPEN',
    unread_for_agent INT NOT NULL DEFAULT 0,
    unread_for_customer INT NOT NULL DEFAULT 0,
    last_message_preview NVARCHAR(255) NULL,
    last_message_at DATETIME2 NULL,
    created_at DATETIME2 NOT NULL DEFAULT SYSDATETIME(),
    updated_at DATETIME2 NOT NULL DEFAULT SYSDATETIME()
);
GO

IF OBJECT_ID(N'support_messages', N'U') IS NULL
CREATE TABLE support_messages (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES support_conversations(id) ON DELETE CASCADE,
    sender_user_id INT NULL REFERENCES users(id) ON DELETE SET NULL,
    sender_role NVARCHAR(20) NOT NULL,
    sender_name NVARCHAR(120) NOT NULL,
    sender_avatar NVARCHAR(500) NULL,
    message_type NVARCHAR(24) NOT NULL DEFAULT N'CHAT',
    content NVARCHAR(2000) NOT NULL,
    created_at DATETIME2 NOT NULL DEFAULT SYSDATETIME()
);
GO
