(function (window, document) {
    'use strict';

    document.addEventListener('DOMContentLoaded', function () {
        var root = document.getElementById('supportPortalRoot');
        if (!root || !window.ShopSupportClient) return;
        var api = window.ShopSupportClient;

        var initialRoomCode = root.getAttribute('data-initial-room') || '';
        var currentUserId = root.getAttribute('data-user-id') || '';
        var pageWsToken = root.getAttribute('data-ws-token') || '';
        if (pageWsToken) {
            api.setTabAuthToken(pageWsToken);
        }
        var attachedProductId = root.getAttribute('data-product-id') || '';
        var attachedProductName = root.getAttribute('data-product-name') || '';
        var serverGuestToken = root.getAttribute('data-guest-token') || '';
        if (serverGuestToken && !api.getGuestToken()) {
            api.setGuestToken(serverGuestToken);
        }

        var runtimeAlert = document.getElementById('portalRuntimeAlert');

        var presenceDot = document.getElementById('portalPresenceDot');
        var presenceText = document.getElementById('portalPresenceText');
        var wsDot = document.getElementById('portalWsDot');
        var wsLabel = document.getElementById('portalWsLabel');

        var roomListEl = document.getElementById('customerRoomList');
        var roomCountEl = document.getElementById('customerRoomCount');
        var btnNewRoom = document.getElementById('btnNewSupportRoom');

        var newTicketView = document.getElementById('portalNewTicketView');
        var threadView = document.getElementById('portalThreadView');
        var createForm = document.getElementById('portalCreateForm');
        var createAlert = document.getElementById('portalCreateAlert');
        var productBanner = document.getElementById('portalSelectedProductBanner');
        var clearProductBtn = document.getElementById('btnClearAttachedProduct');

        var activeRoomCodeEl = document.getElementById('portalActiveRoomCode');
        var activeStatusBadge = document.getElementById('portalActiveStatusBadge');
        var activeTopicEl = document.getElementById('portalActiveTopic');
        var activeSubjectEl = document.getElementById('portalActiveSubject');
        var activeAgentMetaEl = document.getElementById('portalActiveAgentMeta');
        var activeProductLink = document.getElementById('portalActiveProductLink');
        var activeProductName = document.getElementById('portalActiveProductName');
        var btnResolve = document.getElementById('btnCustomerResolve');
        var btnReopen = document.getElementById('btnCustomerReopen');

        var messagesBox = document.getElementById('portalMessagesBox');
        var typingBar = document.getElementById('portalTypingBar');
        var messageInput = document.getElementById('portalMessageInput');
        var sendBtn = document.getElementById('portalSendBtn');

        var selectedTopic = 'Tư vấn sản phẩm';
        var rooms = [];
        var activeRoom = null;
        var typingTimeout = null;
        var remoteTypingTimer = null;

        function showRuntimeError(msg) {
            if (!runtimeAlert) return;
            runtimeAlert.textContent = msg || 'Đã xảy ra lỗi kết nối.';
            runtimeAlert.classList.remove('d-none');
            setTimeout(function () {
                if (runtimeAlert) runtimeAlert.classList.add('d-none');
            }, 6000);
        }

        function subscribeCustomerChannel() {
            if (!stomp.isConnected()) return;
            if (currentUserId) {
                stomp.subscribe('customer_channel', '/topic/support.customer.' + currentUserId, handleCustomerUpdate);
            } else {
                var token = api.getGuestToken();
                if (token) {
                    stomp.subscribe('customer_channel', '/topic/support.guest.' + token, handleCustomerUpdate);
                }
            }
        }

        function handleCustomerUpdate(evt) {
            if (!evt) return;
            if (evt.deletedRoomCode) {
                rooms = rooms.filter(function (r) { return r.roomCode !== evt.deletedRoomCode; });
                if (activeRoom && activeRoom.roomCode === evt.deletedRoomCode) {
                    activeRoom = null;
                    if (messagesBox) messagesBox.innerHTML = '';
                    showNewTicketForm();
                } else {
                    renderRoomList();
                }
                return;
            }
            if (!evt.conversation) return;
            var updatedConv = evt.conversation;
            var incomingMsg = evt.message || null;
            if (activeRoom && activeRoom.roomCode === updatedConv.roomCode) {
                updatedConv.unreadForCustomer = 0;
                activeRoom = updatedConv;
                updateActiveHeader(updatedConv);
                if (incomingMsg) {
                    appendMessage(incomingMsg);
                }
                if (incomingMsg && incomingMsg.senderRole === 'AGENT') {
                    api.fetchJson('/support/api/rooms/' + encodeURIComponent(updatedConv.roomCode) + '/read', { method: 'POST' })
                        .catch(function () {});
                }
            }
            mergeRoom(updatedConv);
            renderRoomList();
        }

        var stomp = api.createStompManager({
            onStateChange: function (state) {
                if (!wsDot || !wsLabel) return;
                wsDot.classList.remove('online', 'connecting');
                if (state === 'online') {
                    wsDot.classList.add('online');
                    wsLabel.textContent = 'Đang trực tuyến';
                } else if (state === 'connecting') {
                    wsDot.classList.add('connecting');
                    wsLabel.textContent = 'Đang kết nối...';
                } else {
                    wsLabel.textContent = 'Chế độ dự phòng';
                }
            },
            onError: showRuntimeError,
            onConnected: function () {
                stomp.subscribe('presence', '/topic/support.presence', updatePresence);
                subscribeCustomerChannel();
                if (activeRoom && activeRoom.roomCode) {
                    subscribeRoom(activeRoom.roomCode);
                }
            }
        });

        function updatePresence(data) {
            if (!data) return;
            var online = (data.onlineAgentsCount || 0) > 0;
            if (presenceDot) presenceDot.classList.toggle('online', online);
            if (presenceText && data.statusLabel) presenceText.textContent = data.statusLabel;
        }

        function showNewTicketForm() {
            activeRoom = null;
            stomp.unsubscribe('room');
            stomp.unsubscribe('typing');
            if (newTicketView) newTicketView.classList.remove('d-none');
            if (threadView) {
                threadView.classList.add('d-none');
                threadView.classList.remove('d-flex');
            }
            renderRoomList();
        }

        function renderRoomList() {
            if (roomCountEl) roomCountEl.textContent = String(rooms.length);
            if (!roomListEl) return;
            if (rooms.length === 0) {
                roomListEl.innerHTML = '<div class="text-center text-muted small py-4 px-2">' +
                    'Chưa có cuộc hội thoại nào.<br>Hãy gửi yêu cầu ở khung bên phải!' +
                    '</div>';
                return;
            }
            roomListEl.innerHTML = rooms.map(function (r) {
                var isActive = activeRoom && activeRoom.roomCode === r.roomCode;
                var unreadHtml = (r.unreadForCustomer || 0) > 0
                    ? '<span class="support-unread-pill">' + r.unreadForCustomer + '</span>'
                    : '';
                return '<button type="button" class="support-room-item ' + (isActive ? 'active' : '') + '" data-room="' + api.escapeHtml(r.roomCode) + '">' +
                    '<div class="support-room-top">' +
                    '<span class="support-room-code">#' + api.escapeHtml(r.roomCode) + '</span>' +
                    '<span class="support-badge-status ' + api.escapeHtml(r.status) + '">' + api.escapeHtml(r.statusLabel || r.status) + '</span>' +
                    '</div>' +
                    '<div class="support-room-title">' + api.escapeHtml(r.subject || r.topic || 'Hỗ trợ') + '</div>' +
                    '<div class="support-room-preview">' + api.escapeHtml(r.lastMessagePreview || 'Bắt đầu cuộc trò chuyện...') + '</div>' +
                    '<div class="support-room-meta">' +
                    '<span>' + api.escapeHtml(api.formatDateTime(r.lastMessageAt || r.createdAt)) + '</span>' +
                    unreadHtml +
                    '</div>' +
                    '</button>';
            }).join('');

            roomListEl.querySelectorAll('.support-room-item').forEach(function (btn) {
                btn.addEventListener('click', function () {
                    var code = btn.getAttribute('data-room');
                    var target = rooms.find(function (x) { return x.roomCode === code; });
                    if (target) openRoom(target);
                });
            });
        }

        function updateActiveHeader(room) {
            if (!room) return;
            if (activeRoomCodeEl) activeRoomCodeEl.textContent = '#' + room.roomCode;
            if (activeStatusBadge) {
                activeStatusBadge.className = 'support-badge-status ' + (room.status || 'OPEN');
                activeStatusBadge.textContent = room.statusLabel || room.status;
            }
            if (activeTopicEl) activeTopicEl.textContent = room.topic || 'Hỗ trợ';
            if (activeSubjectEl) activeSubjectEl.textContent = room.subject || room.topic || 'Hỗ trợ khách hàng';
            if (activeAgentMetaEl) {
                activeAgentMetaEl.textContent = room.assignedAgentName
                    ? ('Nhân viên phụ trách: ' + room.assignedAgentName)
                    : 'Đang chờ nhân viên CSKH tiếp nhận';
            }
            if (activeProductLink && activeProductName) {
                if (room.productId && room.productName) {
                    activeProductLink.href = api.apiUrl('/products/' + room.productId);
                    activeProductName.textContent = room.productName;
                    activeProductLink.classList.remove('d-none');
                } else {
                    activeProductLink.classList.add('d-none');
                }
            }
            if (btnResolve && btnReopen) {
                var resolved = room.status === 'RESOLVED';
                btnResolve.classList.toggle('d-none', resolved);
                btnReopen.classList.toggle('d-none', !resolved);
            }
        }

        function appendMessage(msg) {
            if (!msg || !messagesBox) return;
            if (msg.id && messagesBox.querySelector('[data-msg-id="' + msg.id + '"]')) {
                return;
            }
            messagesBox.insertAdjacentHTML('beforeend', api.renderMessageRow(msg, 'CUSTOMER'));
            messagesBox.scrollTop = messagesBox.scrollHeight;
            if (activeRoom && msg.roomCode === activeRoom.roomCode) {
                activeRoom.lastMessagePreview = msg.content;
                activeRoom.lastMessageAt = msg.createdAt;
                if (msg.senderRole === 'AGENT' && activeRoom.status === 'OPEN') {
                    activeRoom.status = 'IN_PROGRESS';
                    activeRoom.statusLabel = 'Đang hỗ trợ';
                    updateActiveHeader(activeRoom);
                }
                renderRoomList();
            }
        }

        function subscribeRoom(roomCode) {
            if (!stomp.isConnected() || !roomCode) return;
            stomp.subscribe('room', '/topic/support.room.' + roomCode, function (msg) {
                appendMessage(msg);
                if (msg.senderRole === 'SYSTEM') {
                    api.fetchJson('/support/api/rooms/' + encodeURIComponent(roomCode))
                        .then(function (updated) {
                            mergeRoom(updated);
                            if (activeRoom && activeRoom.roomCode === updated.roomCode) {
                                activeRoom = updated;
                                updateActiveHeader(updated);
                            }
                            renderRoomList();
                        })
                        .catch(function () {});
                } else if (msg.senderRole === 'AGENT') {
                    api.fetchJson('/support/api/rooms/' + encodeURIComponent(roomCode) + '/read', { method: 'POST' })
                        .catch(function () {});
                }
            });
            stomp.subscribe('typing', '/topic/support.room.' + roomCode + '.typing', function (evt) {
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

        function mergeRoom(room) {
            if (!room) return;
            var idx = rooms.findIndex(function (r) { return r.roomCode === room.roomCode; });
            if (idx >= 0) {
                rooms[idx] = room;
            } else {
                rooms.unshift(room);
            }
        }

        function openRoom(room) {
            if (!room) return;
            activeRoom = room;
            if (newTicketView) newTicketView.classList.add('d-none');
            if (threadView) {
                threadView.classList.remove('d-none');
                threadView.classList.add('d-flex');
            }
            if (typingBar) typingBar.textContent = '';
            updateActiveHeader(room);
            renderRoomList();

            api.fetchJson('/support/api/rooms/' + encodeURIComponent(room.roomCode) + '/messages')
                .then(function (list) {
                    messagesBox.innerHTML = '';
                    (list || []).forEach(appendMessage);
                    room.unreadForCustomer = 0;
                    renderRoomList();
                    return api.fetchJson('/support/api/rooms/' + encodeURIComponent(room.roomCode) + '/read', { method: 'POST' });
                })
                .catch(function () {});

            subscribeRoom(room.roomCode);
        }

        function loadRooms() {
            return api.fetchJson('/support/api/rooms')
                .then(function (data) {
                    rooms = Array.isArray(data) ? data : [];
                    renderRoomList();
                    if (attachedProductId) {
                        showNewTicketForm();
                        return;
                    }
                    if (initialRoomCode) {
                        var match = rooms.find(function (r) { return r.roomCode === initialRoomCode; });
                        if (match) {
                            openRoom(match);
                            return;
                        }
                    }
                    if (rooms.length > 0) {
                        openRoom(rooms[0]);
                    } else {
                        showNewTicketForm();
                    }
                })
                .catch(function () {
                    rooms = [];
                    renderRoomList();
                    showNewTicketForm();
                });
        }

        function sendMessage(customContent, customType) {
            if (!activeRoom) return;
            var content = typeof customContent === 'string'
                ? customContent.trim()
                : (messageInput ? messageInput.value.trim() : '');
            if (!content) return;
            if (typeof customContent !== 'string' && messageInput) {
                messageInput.value = '';
                messageInput.style.height = 'auto';
            }

            var payload = {
                roomCode: activeRoom.roomCode,
                content: content,
                messageType: customType || 'CHAT',
                guestToken: api.getGuestToken()
            };

            if (stomp.isConnected()) {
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
                }).catch(function (err) {
                    showRuntimeError(err && err.message ? err.message : 'Không thể gửi tin nhắn.');
                });
            }
        }

        // Topic pill selection
        document.querySelectorAll('#portalTopicPills .support-topic-pill').forEach(function (pill) {
            pill.addEventListener('click', function () {
                document.querySelectorAll('#portalTopicPills .support-topic-pill').forEach(function (el) {
                    el.classList.remove('active');
                });
                pill.classList.add('active');
                selectedTopic = pill.getAttribute('data-topic') || 'Hỗ trợ chung';
            });
        });

        if (clearProductBtn && productBanner) {
            clearProductBtn.addEventListener('click', function () {
                attachedProductId = '';
                attachedProductName = '';
                productBanner.classList.add('d-none');
            });
        }

        if (btnNewRoom) {
            btnNewRoom.addEventListener('click', showNewTicketForm);
        }

        if (createForm) {
            createForm.addEventListener('submit', function (e) {
                e.preventDefault();
                if (createAlert) {
                    createAlert.classList.add('d-none');
                    createAlert.textContent = '';
                }
                var nameEl = document.getElementById('portalGuestName');
                var emailEl = document.getElementById('portalGuestEmail');
                var subjectEl = document.getElementById('portalSubject');
                var msgEl = document.getElementById('portalInitialMessage');

                var payload = {
                    customerName: nameEl ? nameEl.value : '',
                    customerEmail: emailEl ? emailEl.value : '',
                    guestToken: api.getGuestToken(),
                    topic: selectedTopic,
                    subject: subjectEl ? subjectEl.value : '',
                    initialMessage: msgEl ? msgEl.value : '',
                    productId: attachedProductId ? Number(attachedProductId) : null
                };

                api.fetchJson('/support/api/rooms', { method: 'POST', body: payload })
                    .then(function (created) {
                        if (created && created.guestToken) {
                            api.setGuestToken(created.guestToken);
                            subscribeCustomerChannel();
                        }
                        if (msgEl) msgEl.value = '';
                        if (subjectEl) subjectEl.value = '';
                        attachedProductId = '';
                        if (productBanner) productBanner.classList.add('d-none');
                        mergeRoom(created);
                        openRoom(created);
                    })
                    .catch(function (err) {
                        if (createAlert) {
                            createAlert.textContent = err.message || 'Không thể tạo cuộc hội thoại.';
                            createAlert.classList.remove('d-none');
                        }
                    });
            });
        }

        if (sendBtn) {
            sendBtn.addEventListener('click', function () { sendMessage(); });
        }

        if (messageInput) {
            messageInput.addEventListener('keydown', function (e) {
                if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    sendMessage();
                }
            });
            messageInput.addEventListener('input', function () {
                if (!activeRoom || !stomp.isConnected()) return;
                stomp.send('/app/support.typing', {
                    roomCode: activeRoom.roomCode,
                    typing: true,
                    guestToken: api.getGuestToken()
                });
                clearTimeout(typingTimeout);
                typingTimeout = setTimeout(function () {
                    if (activeRoom && stomp.isConnected()) {
                        stomp.send('/app/support.typing', {
                            roomCode: activeRoom.roomCode,
                            typing: false,
                            guestToken: api.getGuestToken()
                        });
                    }
                }, 1500);
            });
        }

        document.querySelectorAll('.customer-product-pick').forEach(function (btn) {
            btn.addEventListener('click', function () {
                var id = btn.getAttribute('data-id');
                var name = btn.getAttribute('data-name');
                if (id && name) {
                    sendMessage(id + '|' + name, 'PRODUCT_REF');
                }
            });
        });

        function changeStatus(nextStatus) {
            if (!activeRoom) return;
            api.fetchJson('/support/api/rooms/' + encodeURIComponent(activeRoom.roomCode) + '/status', {
                method: 'PATCH',
                body: { status: nextStatus, guestToken: api.getGuestToken() }
            }).then(function (updated) {
                activeRoom = updated;
                mergeRoom(updated);
                updateActiveHeader(updated);
                renderRoomList();
            }).catch(function () {});
        }

        if (btnResolve) {
            btnResolve.addEventListener('click', function () { changeStatus('RESOLVED'); });
        }
        if (btnReopen) {
            btnReopen.addEventListener('click', function () { changeStatus('OPEN'); });
        }

        api.fetchJson('/support/api/presence').then(updatePresence).catch(function () {});
        stomp.connect();
        loadRooms();
    });
})(window, document);
