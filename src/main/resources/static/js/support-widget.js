(function (window, document) {
    'use strict';

    document.addEventListener('DOMContentLoaded', function () {
        var root = document.getElementById('supportWidgetRoot');
        if (!root || !window.ShopSupportClient) {
            return;
        }
        var api = window.ShopSupportClient;

        var launcher = document.getElementById('supportWidgetLauncher');
        var panel = document.getElementById('supportWidgetPanel');
        var closeBtn = document.getElementById('supportWidgetClose');
        var presenceDot = document.getElementById('widgetPresenceDot');
        var headerDot = document.getElementById('widgetHeaderDot');
        var presenceText = document.getElementById('widgetPresenceText');
        var unreadBadge = document.getElementById('widgetUnreadBadge');

        var startView = document.getElementById('widgetStartView');
        var startForm = document.getElementById('widgetStartForm');
        var startError = document.getElementById('widgetStartError');
        var chatView = document.getElementById('widgetChatView');
        var messagesBox = document.getElementById('widgetMessages');
        var typingBar = document.getElementById('widgetTypingBar');
        var roomCodeEl = document.getElementById('widgetRoomCode');
        var roomTopicEl = document.getElementById('widgetRoomTopic');
        var msgInput = document.getElementById('widgetMsgInput');
        var sendBtn = document.getElementById('widgetSendBtn');
        var newTicketBtn = document.getElementById('widgetNewTicketBtn');

        var activeRoom = null;
        var stomp = null;
        var typingTimeout = null;
        var remoteTypingTimer = null;
        var loadedOnce = false;
        var unreadCount = 0;
        var currentUserId = root.getAttribute('data-user-id') || '';
        var isAuthenticated = root.getAttribute('data-authenticated') === 'true';

        function updatePresence(data) {
            var count = data && data.onlineAgentsCount ? data.onlineAgentsCount : 0;
            var online = count > 0;
            if (presenceDot) {
                presenceDot.classList.toggle('online', online);
            }
            if (headerDot) {
                headerDot.classList.toggle('online', online);
            }
            if (presenceText) {
                presenceText.textContent = online
                    ? ('CSKH trực tuyến (' + count + ')')
                    : 'Hỗ trợ 24/7 (Trực tuyến)';
            }
        }

        function setUnread(n) {
            unreadCount = Math.max(0, n || 0);
            if (!unreadBadge) return;
            if (unreadCount > 0) {
                unreadBadge.textContent = unreadCount > 99 ? '99+' : String(unreadCount);
                unreadBadge.classList.remove('d-none');
            } else {
                unreadBadge.classList.add('d-none');
            }
        }

        function appendMessage(msg) {
            if (!msg || !messagesBox) return;
            if (msg.id && messagesBox.querySelector('[data-msg-id="' + msg.id + '"]')) {
                return;
            }
            messagesBox.insertAdjacentHTML('beforeend', api.renderMessageRow(msg, 'CUSTOMER'));
            messagesBox.scrollTop = messagesBox.scrollHeight;
            if (!panel.classList.contains('open') && msg.senderRole === 'AGENT') {
                setUnread(unreadCount + 1);
            }
        }

        function subscribeRoom(roomCode) {
            if (!stomp || !stomp.isConnected() || !roomCode) return;
            stomp.subscribe('widget_room', '/topic/support.room.' + roomCode, function (msg) {
                appendMessage(msg);
                if (panel.classList.contains('open') && msg.senderRole === 'AGENT') {
                    api.fetchJson('/support/api/rooms/' + encodeURIComponent(roomCode) + '/read', { method: 'POST' })
                        .catch(function () {});
                }
            });
            stomp.subscribe('widget_typing', '/topic/support.room.' + roomCode + '.typing', function (evt) {
                if (!evt || evt.senderRole !== 'AGENT' || !typingBar) return;
                if (evt.typing) {
                    typingBar.textContent = (evt.senderName || 'Nhân viên CSKH') + ' đang nhập...';
                    clearTimeout(remoteTypingTimer);
                    remoteTypingTimer = setTimeout(function () {
                        typingBar.textContent = '';
                    }, 3500);
                } else {
                    typingBar.textContent = '';
                }
            });
        }

        function subscribeCustomerChannel() {
            if (!stomp || !stomp.isConnected()) return;
            if (currentUserId) {
                stomp.subscribe('widget_customer', '/topic/support.customer.' + currentUserId, handleCustomerUpdate);
            } else {
                var token = api.getGuestToken();
                if (token) {
                    stomp.subscribe('widget_customer', '/topic/support.guest.' + token, handleCustomerUpdate);
                }
            }
        }

        function handleCustomerUpdate(evt) {
            if (!evt) return;
            if (evt.deletedRoomCode) {
                if (activeRoom && activeRoom.roomCode === evt.deletedRoomCode) {
                    activeRoom = null;
                    if (messagesBox) messagesBox.innerHTML = '';
                    openRoom(null);
                }
                return;
            }
            if (!evt.conversation) return;
            var conv = evt.conversation;
            var msg = evt.message || null;
            if (activeRoom && activeRoom.roomCode === conv.roomCode) {
                activeRoom = conv;
                if (msg) {
                    appendMessage(msg);
                }
                if (panel.classList.contains('open') && msg && msg.senderRole === 'AGENT') {
                    api.fetchJson('/support/api/rooms/' + encodeURIComponent(conv.roomCode) + '/read', { method: 'POST' })
                        .catch(function () {});
                }
            } else if (msg && msg.senderRole === 'AGENT') {
                setUnread(unreadCount + 1);
            }
        }

        function ensureStomp() {
            if (stomp) return;
            stomp = api.createStompManager({
                onConnected: function () {
                    stomp.subscribe('widget_presence', '/topic/support.presence', updatePresence);
                    subscribeCustomerChannel();
                    if (activeRoom && activeRoom.roomCode) {
                        subscribeRoom(activeRoom.roomCode);
                    }
                }
            });
            stomp.connect();
        }

        function openRoom(room) {
            activeRoom = room;
            if (!room) {
                startView.classList.remove('d-none');
                chatView.classList.add('d-none');
                chatView.classList.remove('d-flex');
                return;
            }
            startView.classList.add('d-none');
            chatView.classList.remove('d-none');
            chatView.classList.add('d-flex');
            if (roomCodeEl) roomCodeEl.textContent = '#' + room.roomCode;
            if (roomTopicEl) roomTopicEl.textContent = room.topic || 'Hỗ trợ';

            api.fetchJson('/support/api/rooms/' + encodeURIComponent(room.roomCode) + '/messages')
                .then(function (list) {
                    messagesBox.innerHTML = '';
                    (list || []).forEach(function (m) {
                        appendMessage(m);
                    });
                    setUnread(0);
                    return api.fetchJson('/support/api/rooms/' + encodeURIComponent(room.roomCode) + '/read', { method: 'POST' });
                })
                .catch(function () {});

            ensureStomp();
            subscribeRoom(room.roomCode);
        }

        function loadExistingRooms() {
            api.fetchJson('/support/api/presence').then(updatePresence).catch(function () {});
            if (loadedOnce) return;
            loadedOnce = true;
            api.fetchJson('/support/api/rooms')
                .then(function (rooms) {
                    if (Array.isArray(rooms) && rooms.length > 0) {
                        var preferred = rooms.find(function (r) { return r.status !== 'RESOLVED'; }) || rooms[0];
                        var totalUnread = rooms.reduce(function (acc, r) { return acc + (r.unreadForCustomer || 0); }, 0);
                        if (!panel.classList.contains('open')) {
                            setUnread(totalUnread);
                        }
                        openRoom(preferred);
                    } else {
                        openRoom(null);
                    }
                })
                .catch(function () {
                    openRoom(null);
                });
        }

        function togglePanel(forceOpen) {
            var next = typeof forceOpen === 'boolean' ? forceOpen : !panel.classList.contains('open');
            panel.classList.toggle('open', next);
            launcher.setAttribute('aria-expanded', next ? 'true' : 'false');
            if (next) {
                ensureStomp();
                loadExistingRooms();
                setUnread(0);
                if (activeRoom && activeRoom.roomCode) {
                    api.fetchJson('/support/api/rooms/' + encodeURIComponent(activeRoom.roomCode) + '/read', { method: 'POST' })
                        .catch(function () {});
                }
            }
        }

        launcher.addEventListener('click', function () {
            togglePanel();
        });
        if (closeBtn) {
            closeBtn.addEventListener('click', function () {
                togglePanel(false);
            });
        }
        if (newTicketBtn) {
            newTicketBtn.addEventListener('click', function () {
                if (stomp) {
                    stomp.unsubscribe('widget_room');
                    stomp.unsubscribe('widget_typing');
                }
                openRoom(null);
            });
        }

        if (startForm) {
            startForm.addEventListener('submit', function (e) {
                e.preventDefault();
                if (startError) {
                    startError.classList.add('d-none');
                    startError.textContent = '';
                }
                var guestNameInput = document.getElementById('widgetGuestName');
                var guestEmailInput = document.getElementById('widgetGuestEmail');
                var topicInput = document.getElementById('widgetTopic');
                var msgField = document.getElementById('widgetInitialMsg');

                var payload = {
                    customerName: guestNameInput ? guestNameInput.value : '',
                    customerEmail: guestEmailInput ? guestEmailInput.value : '',
                    topic: topicInput ? topicInput.value : 'Hỗ trợ chung',
                    initialMessage: msgField ? msgField.value : '',
                    guestToken: api.getGuestToken()
                };

                api.fetchJson('/support/api/rooms', { method: 'POST', body: payload })
                    .then(function (created) {
                        if (created && created.guestToken) {
                            api.setGuestToken(created.guestToken);
                            subscribeCustomerChannel();
                        }
                        if (msgField) msgField.value = '';
                        openRoom(created);
                    })
                    .catch(function (err) {
                        if (startError) {
                            startError.textContent = err.message || 'Không thể khởi tạo cuộc trò chuyện.';
                            startError.classList.remove('d-none');
                        }
                    });
            });
        }

        function sendWidgetMessage() {
            if (!activeRoom || !msgInput) return;
            var content = (msgInput.value || '').trim();
            if (!content) return;
            msgInput.value = '';
            msgInput.style.height = 'auto';

            var payload = {
                roomCode: activeRoom.roomCode,
                content: content,
                messageType: 'CHAT',
                guestToken: api.getGuestToken()
            };

            if (stomp && stomp.isConnected()) {
                stomp.send('/app/support.send', payload);
                stomp.send('/app/support.typing', {
                    roomCode: activeRoom.roomCode,
                    typing: false,
                    guestToken: api.getGuestToken()
                });
            } else {
                api.fetchJson('/support/api/rooms/' + encodeURIComponent(activeRoom.roomCode) + '/messages', {
                    method: 'POST',
                    body: payload
                }).then(function (msg) {
                    appendMessage(msg);
                    return api.fetchJson('/support/api/rooms/' + encodeURIComponent(activeRoom.roomCode) + '/messages');
                }).then(function (list) {
                    if (Array.isArray(list)) {
                        list.forEach(appendMessage);
                    }
                }).catch(function () {});
            }
        }

        if (sendBtn) {
            sendBtn.addEventListener('click', sendWidgetMessage);
        }
        if (msgInput) {
            msgInput.addEventListener('keydown', function (e) {
                if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    sendWidgetMessage();
                }
            });
            msgInput.addEventListener('input', function () {
                if (!activeRoom || !stomp || !stomp.isConnected()) return;
                stomp.send('/app/support.typing', {
                    roomCode: activeRoom.roomCode,
                    typing: true,
                    guestToken: api.getGuestToken()
                });
                clearTimeout(typingTimeout);
                typingTimeout = setTimeout(function () {
                    if (activeRoom && stomp && stomp.isConnected()) {
                        stomp.send('/app/support.typing', {
                            roomCode: activeRoom.roomCode,
                            typing: false,
                            guestToken: api.getGuestToken()
                        });
                    }
                }, 1500);
            });
        }

        // Lock tab token (if authenticated) and start realtime presence/unread sync
        api.fetchJson('/support/api/presence').then(updatePresence).catch(function () {});
        if (isAuthenticated) {
            api.fetchJson('/support/api/session-token', { skipTabAuth: true })
                .then(function (info) {
                    if (info && info.token) {
                        api.setTabAuthToken(info.token);
                    }
                    if (info && info.userId) {
                        currentUserId = String(info.userId);
                    }
                })
                .catch(function () {})
                .finally(function () {
                    ensureStomp();
                    loadExistingRooms();
                });
        } else if (api.getGuestToken()) {
            ensureStomp();
            loadExistingRooms();
        }
    });
})(window, document);
