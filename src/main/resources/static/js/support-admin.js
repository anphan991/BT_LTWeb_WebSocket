(function (window, document) {
    'use strict';

    document.addEventListener('DOMContentLoaded', function () {
        var root = document.getElementById('adminSupportRoot');
        if (!root || !window.ShopSupportClient) return;
        var api = window.ShopSupportClient;

        var initialRoomCode = root.getAttribute('data-initial-room') || '';
        var isAdminDesk = root.getAttribute('data-is-admin') === 'true';
        var pageWsToken = root.getAttribute('data-ws-token') || '';
        if (pageWsToken) {
            api.setTabAuthToken(pageWsToken);
        }
        var errorBanner = document.getElementById('agentErrorBanner');
        var wsDot = document.getElementById('agentWsDot');
        var wsStatus = document.getElementById('agentWsStatus');

        var statOpen = document.getElementById('statOpenCount');
        var statInProgress = document.getElementById('statInProgressCount');
        var statResolved = document.getElementById('statResolvedCount');
        var statUnread = document.getElementById('statUnreadCount');

        var searchInput = document.getElementById('agentRoomSearch');
        var refreshBtn = document.getElementById('btnRefreshAgentRooms');
        var roomListEl = document.getElementById('agentRoomList');

        var emptyState = document.getElementById('agentEmptyState');
        var threadView = document.getElementById('agentThreadView');
        var activeRoomCodeEl = document.getElementById('agentActiveRoomCode');
        var activeStatusBadge = document.getElementById('agentActiveStatusBadge');
        var activeTopicEl = document.getElementById('agentActiveTopic');
        var activeTitleEl = document.getElementById('agentActiveTitle');
        var activeSubMetaEl = document.getElementById('agentActiveSubMeta');

        var btnClaim = document.getElementById('btnAgentClaim');
        var btnResolve = document.getElementById('btnAgentResolve');
        var btnReopen = document.getElementById('btnAgentReopen');
        var btnDelete = document.getElementById('btnAgentDelete');
        var deleteConfirmBar = document.getElementById('agentDeleteConfirmBar');
        var btnDeleteConfirm = document.getElementById('btnAgentDeleteConfirm');
        var btnDeleteCancel = document.getElementById('btnAgentDeleteCancel');

        var messagesBox = document.getElementById('agentMessagesBox');
        var typingBar = document.getElementById('agentTypingBar');
        var msgInput = document.getElementById('agentMessageInput');
        var sendBtn = document.getElementById('agentSendBtn');
        var productMenu = document.getElementById('agentProductMenu');

        var ctxCustomerName = document.getElementById('ctxCustomerName');
        var ctxCustomerType = document.getElementById('ctxCustomerType');
        var ctxCustomerEmail = document.getElementById('ctxCustomerEmail');
        var ctxAgentName = document.getElementById('ctxAgentName');
        var ctxProductWrap = document.getElementById('ctxProductWrap');
        var ctxRoomCodeDisplay = document.getElementById('ctxRoomCodeDisplay');

        var currentFilterStatus = 'ALL';
        var rooms = [];
        var activeRoom = null;
        var typingTimeout = null;
        var remoteTypingTimer = null;
        var searchDebounce = null;

        function showAgentError(msg) {
            if (!errorBanner) return;
            errorBanner.textContent = msg || 'Không thể thực hiện thao tác CSKH.';
            errorBanner.classList.remove('d-none');
            setTimeout(function () {
                if (errorBanner) errorBanner.classList.add('d-none');
            }, 6000);
        }

        var stomp = api.createStompManager({
            onStateChange: function (state) {
                if (!wsDot || !wsStatus) return;
                wsDot.classList.remove('online', 'connecting');
                if (state === 'online') {
                    wsDot.classList.add('online');
                    wsStatus.textContent = 'Đang trực tuyến';
                } else if (state === 'connecting') {
                    wsDot.classList.add('connecting');
                    wsStatus.textContent = 'Đang kết nối...';
                } else {
                    wsStatus.textContent = 'Chế độ dự phòng';
                }
            },
            onError: showAgentError,
            onConnected: function () {
                stomp.subscribe('agent_queue', '/topic/support.agents', function (updatedRoom) {
                    if (!updatedRoom || !updatedRoom.roomCode) return;
                    if (updatedRoom.deleted) {
                        removeDeletedRoom(updatedRoom.roomCode);
                        return;
                    }
                    mergeRoom(updatedRoom);
                    if (activeRoom && activeRoom.roomCode === updatedRoom.roomCode) {
                        activeRoom = updatedRoom;
                        updateThreadHeader(updatedRoom);
                    }
                    renderRoomList();
                    refreshStats();
                });
                if (activeRoom && activeRoom.roomCode) {
                    subscribeRoom(activeRoom.roomCode);
                }
            }
        });

        function refreshStats() {
            api.fetchJson('/support/api/agent/stats')
                .then(function (stats) {
                    if (!stats) return;
                    if (statOpen) statOpen.textContent = String(stats.openCount || 0);
                    if (statInProgress) statInProgress.textContent = String(stats.inProgressCount || 0);
                    if (statResolved) statResolved.textContent = String(stats.resolvedCount || 0);
                    if (statUnread) statUnread.textContent = String(stats.totalUnreadForAgent || 0);
                })
                .catch(function () {});
        }

        function matchesFilters(room) {
            if (currentFilterStatus !== 'ALL' && room.status !== currentFilterStatus) {
                return false;
            }
            var kw = searchInput ? (searchInput.value || '').trim().toLowerCase() : '';
            if (!kw) return true;
            var haystack = [
                room.roomCode,
                room.customerName,
                room.customerEmail,
                room.topic,
                room.subject,
                room.productName,
                room.lastMessagePreview
            ].join(' ').toLowerCase();
            return haystack.indexOf(kw) >= 0;
        }

        function sortRooms(list) {
            var order = { OPEN: 0, IN_PROGRESS: 1, RESOLVED: 2 };
            return list.slice().sort(function (a, b) {
                var oa = order[a.status] !== undefined ? order[a.status] : 9;
                var ob = order[b.status] !== undefined ? order[b.status] : 9;
                if (oa !== ob) return oa - ob;
                var ta = String(a.lastMessageAt || a.createdAt || '');
                var tb = String(b.lastMessageAt || b.createdAt || '');
                return tb.localeCompare(ta);
            });
        }

        function mergeRoom(room) {
            var idx = rooms.findIndex(function (r) { return r.roomCode === room.roomCode; });
            if (idx >= 0) {
                rooms[idx] = room;
            } else {
                rooms.unshift(room);
            }
            rooms = sortRooms(rooms);
        }

        function renderRoomList() {
            if (!roomListEl) return;
            var filtered = rooms.filter(matchesFilters);
            if (filtered.length === 0) {
                roomListEl.innerHTML = '<div class="text-center text-muted small py-4 px-2">Không có yêu cầu hỗ trợ nào phù hợp.</div>';
                return;
            }
            roomListEl.innerHTML = filtered.map(function (r) {
                var isActive = activeRoom && activeRoom.roomCode === r.roomCode;
                var unreadHtml = (r.unreadForAgent || 0) > 0
                    ? '<span class="support-unread-pill">' + r.unreadForAgent + '</span>'
                    : '';
                var guestTag = r.guest ? ' · Khách vãng lai' : (r.customerUsername ? ' · @' + r.customerUsername : '');
                return '<button type="button" class="support-room-item ' + (isActive ? 'active' : '') + '" data-room="' + api.escapeHtml(r.roomCode) + '">' +
                    '<div class="support-room-top">' +
                    '<span class="support-room-code">#' + api.escapeHtml(r.roomCode) + '</span>' +
                    '<span class="support-badge-status ' + api.escapeHtml(r.status) + '">' + api.escapeHtml(r.statusLabel || r.status) + '</span>' +
                    '</div>' +
                    '<div class="support-room-title">' + api.escapeHtml(r.customerName) + '<span class="fw-normal text-muted">' + api.escapeHtml(guestTag) + '</span></div>' +
                    '<div class="support-room-preview">' + api.escapeHtml(r.lastMessagePreview || r.subject || r.topic) + '</div>' +
                    '<div class="support-room-meta">' +
                    '<span>' + api.escapeHtml(r.topic || 'Hỗ trợ') + ' · ' + api.escapeHtml(api.formatDateTime(r.lastMessageAt || r.createdAt)) + '</span>' +
                    unreadHtml +
                    '</div>' +
                    '</button>';
            }).join('');

            roomListEl.querySelectorAll('.support-room-item').forEach(function (btn) {
                btn.addEventListener('click', function () {
                    var code = btn.getAttribute('data-room');
                    var found = rooms.find(function (x) { return x.roomCode === code; });
                    if (found) openRoom(found);
                });
            });
        }

        function updateThreadHeader(room) {
            if (!room) return;
            if (activeRoomCodeEl) activeRoomCodeEl.textContent = '#' + room.roomCode;
            if (activeStatusBadge) {
                activeStatusBadge.className = 'support-badge-status ' + (room.status || 'OPEN');
                activeStatusBadge.textContent = room.statusLabel || room.status;
            }
            if (activeTopicEl) activeTopicEl.textContent = room.topic || 'Hỗ trợ';
            if (activeTitleEl) activeTitleEl.textContent = room.customerName + (room.subject ? (' — ' + room.subject) : '');
            if (activeSubMetaEl) {
                activeSubMetaEl.textContent = room.assignedAgentName
                    ? ('Phụ trách: ' + room.assignedAgentName)
                    : 'Chưa có nhân viên tiếp nhận';
            }

            if (btnClaim) {
                btnClaim.classList.toggle('d-none', room.status === 'RESOLVED');
            }
            if (btnResolve && btnReopen) {
                var resolved = room.status === 'RESOLVED';
                btnResolve.classList.toggle('d-none', resolved);
                btnReopen.classList.toggle('d-none', !resolved);
            }

            if (ctxCustomerName) ctxCustomerName.textContent = room.customerName || '-';
            if (ctxCustomerType) {
                ctxCustomerType.textContent = room.guest
                    ? 'Khách vãng lai (Guest)'
                    : ('Thành viên (@' + (room.customerUsername || 'user') + ')');
            }
            if (ctxCustomerEmail) ctxCustomerEmail.textContent = room.customerEmail || 'Chưa cung cấp';
            if (ctxAgentName) ctxAgentName.textContent = room.assignedAgentName || 'Chưa phân công';
            if (ctxRoomCodeDisplay) ctxRoomCodeDisplay.textContent = '#' + room.roomCode;
            if (ctxProductWrap) {
                if (room.productId && room.productName) {
                    ctxProductWrap.innerHTML = '<a class="support-product-chip mt-1" target="_blank" href="' +
                        api.escapeHtml(api.apiUrl('/products/' + room.productId)) + '">' +
                        '<i class="bi bi-box-seam"></i><span>' + api.escapeHtml(room.productName) + '</span></a>';
                } else {
                    ctxProductWrap.innerHTML = '<strong class="text-muted">Không có</strong>';
                }
            }
        }

        function appendMessage(msg) {
            if (!msg || !messagesBox) return;
            if (msg.id && messagesBox.querySelector('[data-msg-id="' + msg.id + '"]')) {
                return;
            }
            messagesBox.insertAdjacentHTML('beforeend', api.renderMessageRow(msg, 'AGENT'));
            messagesBox.scrollTop = messagesBox.scrollHeight;
        }

        function subscribeRoom(roomCode) {
            if (!stomp.isConnected() || !roomCode) return;
            stomp.subscribe('agent_room', '/topic/support.room.' + roomCode, function (msg) {
                appendMessage(msg);
                if (msg.senderRole === 'CUSTOMER') {
                    api.fetchJson('/support/api/agent/rooms/' + encodeURIComponent(roomCode) + '/read', { method: 'POST' })
                        .then(function (updated) {
                            mergeRoom(updated);
                            renderRoomList();
                            refreshStats();
                        })
                        .catch(function () {});
                }
            });
            stomp.subscribe('agent_typing', '/topic/support.room.' + roomCode + '.typing', function (evt) {
                if (!evt || evt.senderRole !== 'CUSTOMER' || !typingBar) return;
                if (evt.typing) {
                    typingBar.textContent = (evt.senderName || 'Khách hàng') + ' đang nhập...';
                    clearTimeout(remoteTypingTimer);
                    remoteTypingTimer = setTimeout(function () {
                        typingBar.textContent = '';
                    }, 3500);
                } else {
                    typingBar.textContent = '';
                }
            });
        }

        function hideDeleteConfirm() {
            if (deleteConfirmBar) {
                deleteConfirmBar.classList.add('d-none');
                deleteConfirmBar.classList.remove('d-inline-flex');
            }
            if (btnDelete) {
                btnDelete.classList.remove('d-none');
            }
        }

        function removeDeletedRoom(roomCode) {
            if (!roomCode) return;
            rooms = rooms.filter(function (r) { return r.roomCode !== roomCode; });
            if (activeRoom && activeRoom.roomCode === roomCode) {
                activeRoom = null;
                stomp.unsubscribe('agent_room');
                stomp.unsubscribe('agent_typing');
                if (messagesBox) messagesBox.innerHTML = '';
                if (threadView) {
                    threadView.classList.add('d-none');
                    threadView.classList.remove('d-flex');
                }
                if (emptyState) {
                    emptyState.classList.remove('d-none');
                    emptyState.classList.add('d-flex');
                }
                hideDeleteConfirm();
            }
            renderRoomList();
            refreshStats();
        }

        function openRoom(room) {
            if (!room) return;
            activeRoom = room;
            hideDeleteConfirm();
            if (emptyState) {
                emptyState.classList.add('d-none');
                emptyState.classList.remove('d-flex');
            }
            if (threadView) {
                threadView.classList.remove('d-none');
                threadView.classList.add('d-flex');
            }
            if (typingBar) typingBar.textContent = '';
            updateThreadHeader(room);
            renderRoomList();

            api.fetchJson('/support/api/rooms/' + encodeURIComponent(room.roomCode) + '/messages')
                .then(function (list) {
                    messagesBox.innerHTML = '';
                    (list || []).forEach(appendMessage);
                    return api.fetchJson('/support/api/agent/rooms/' + encodeURIComponent(room.roomCode) + '/read', { method: 'POST' });
                })
                .then(function (updated) {
                    if (updated) {
                        activeRoom = updated;
                        mergeRoom(updated);
                        renderRoomList();
                        refreshStats();
                    }
                })
                .catch(function () {});

            subscribeRoom(room.roomCode);
        }

        function loadRooms() {
            var params = [];
            if (currentFilterStatus && currentFilterStatus !== 'ALL') {
                params.push('status=' + encodeURIComponent(currentFilterStatus));
            }
            var kw = searchInput ? searchInput.value.trim() : '';
            if (kw) {
                params.push('keyword=' + encodeURIComponent(kw));
            }
            var url = '/support/api/agent/rooms' + (params.length ? ('?' + params.join('&')) : '');
            return api.fetchJson(url)
                .then(function (list) {
                    rooms = sortRooms(Array.isArray(list) ? list : []);
                    renderRoomList();
                    if (!activeRoom) {
                        if (initialRoomCode) {
                            var target = rooms.find(function (r) { return r.roomCode === initialRoomCode; });
                            if (target) openRoom(target);
                        } else if (rooms.length > 0) {
                            openRoom(rooms[0]);
                        }
                    }
                })
                .catch(function () {});
        }

        function loadProductsForMenu() {
            if (!productMenu) return;
            api.fetchJson('/support/api/products')
                .then(function (list) {
                    if (!Array.isArray(list) || list.length === 0) {
                        productMenu.innerHTML = '<li class="dropdown-item small text-muted">Chưa có sản phẩm</li>';
                        return;
                    }
                    productMenu.innerHTML = list.map(function (p) {
                        return '<li><button type="button" class="dropdown-item small agent-product-pick" ' +
                            'data-id="' + api.escapeHtml(p.id) + '" data-name="' + api.escapeHtml(p.name) + '">' +
                            '<strong>' + api.escapeHtml(p.name) + '</strong></button></li>';
                    }).join('');
                    productMenu.querySelectorAll('.agent-product-pick').forEach(function (btn) {
                        btn.addEventListener('click', function () {
                            sendAgentMessage(btn.getAttribute('data-id') + '|' + btn.getAttribute('data-name'), 'PRODUCT_REF');
                        });
                    });
                })
                .catch(function () {});
        }

        function sendAgentMessage(customContent, customType) {
            if (!activeRoom) return;
            var content = typeof customContent === 'string'
                ? customContent.trim()
                : (msgInput ? msgInput.value.trim() : '');
            if (!content) return;
            if (typeof customContent !== 'string' && msgInput) {
                msgInput.value = '';
                msgInput.style.height = 'auto';
            }

            var payload = {
                roomCode: activeRoom.roomCode,
                content: content,
                messageType: customType || 'CHAT'
            };

            if (stomp.isConnected()) {
                stomp.send('/app/support.agent.send', payload);
                stomp.send('/app/support.typing', {
                    roomCode: activeRoom.roomCode,
                    senderRole: 'AGENT',
                    typing: false
                });
            } else {
                api.fetchJson('/support/api/agent/rooms/' + encodeURIComponent(activeRoom.roomCode) + '/messages', {
                    method: 'POST',
                    body: payload
                }).then(appendMessage).catch(function (err) {
                    showAgentError(err && err.message ? err.message : 'Không thể gửi phản hồi.');
                });
            }
        }

        document.querySelectorAll('#agentStatusFilters .support-filter-pill').forEach(function (pill) {
            pill.addEventListener('click', function () {
                document.querySelectorAll('#agentStatusFilters .support-filter-pill').forEach(function (el) {
                    el.classList.remove('active');
                });
                pill.classList.add('active');
                currentFilterStatus = pill.getAttribute('data-status') || 'ALL';
                renderRoomList();
            });
        });

        if (searchInput) {
            searchInput.addEventListener('input', function () {
                clearTimeout(searchDebounce);
                searchDebounce = setTimeout(renderRoomList, 150);
            });
        }
        if (refreshBtn) {
            refreshBtn.addEventListener('click', function () {
                loadRooms();
                refreshStats();
            });
        }

        if (btnClaim) {
            btnClaim.addEventListener('click', function () {
                if (!activeRoom) return;
                api.fetchJson('/support/api/agent/rooms/' + encodeURIComponent(activeRoom.roomCode) + '/claim', {
                    method: 'POST'
                }).then(function (updated) {
                    activeRoom = updated;
                    mergeRoom(updated);
                    updateThreadHeader(updated);
                    renderRoomList();
                    refreshStats();
                }).catch(function (err) {
                    showAgentError(err && err.message ? err.message : 'Không thể tiếp nhận hội thoại.');
                });
            });
        }

        function setAgentStatus(nextStatus) {
            if (!activeRoom) return;
            api.fetchJson('/support/api/agent/rooms/' + encodeURIComponent(activeRoom.roomCode) + '/status', {
                method: 'PATCH',
                body: { status: nextStatus }
            }).then(function (updated) {
                activeRoom = updated;
                mergeRoom(updated);
                updateThreadHeader(updated);
                renderRoomList();
                refreshStats();
            }).catch(function () {});
        }

        if (btnResolve) btnResolve.addEventListener('click', function () { setAgentStatus('RESOLVED'); });
        if (btnReopen) btnReopen.addEventListener('click', function () { setAgentStatus('IN_PROGRESS'); });

        if (isAdminDesk && btnDelete && deleteConfirmBar && btnDeleteConfirm && btnDeleteCancel) {
            btnDelete.addEventListener('click', function () {
                if (!activeRoom) return;
                btnDelete.classList.add('d-none');
                deleteConfirmBar.classList.remove('d-none');
                deleteConfirmBar.classList.add('d-inline-flex');
            });
            btnDeleteCancel.addEventListener('click', hideDeleteConfirm);
            btnDeleteConfirm.addEventListener('click', function () {
                if (!activeRoom) return;
                var targetCode = activeRoom.roomCode;
                btnDeleteConfirm.disabled = true;
                api.fetchJson('/support/api/admin/rooms/' + encodeURIComponent(targetCode), {
                    method: 'DELETE'
                }).then(function () {
                    removeDeletedRoom(targetCode);
                }).catch(function (err) {
                    hideDeleteConfirm();
                    showAgentError(err && err.message ? err.message : 'Không thể xóa cuộc hội thoại.');
                }).finally(function () {
                    btnDeleteConfirm.disabled = false;
                });
            });
        }

        document.querySelectorAll('.support-quick-reply-btn').forEach(function (btn) {
            btn.addEventListener('click', function () {
                var txt = btn.getAttribute('data-reply') || '';
                if (msgInput && txt) {
                    msgInput.value = txt;
                    msgInput.focus();
                }
            });
        });

        if (sendBtn) {
            sendBtn.addEventListener('click', function () { sendAgentMessage(); });
        }
        if (msgInput) {
            msgInput.addEventListener('keydown', function (e) {
                if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    sendAgentMessage();
                }
            });
            msgInput.addEventListener('input', function () {
                if (!activeRoom || !stomp.isConnected()) return;
                stomp.send('/app/support.typing', {
                    roomCode: activeRoom.roomCode,
                    senderRole: 'AGENT',
                    typing: true
                });
                clearTimeout(typingTimeout);
                typingTimeout = setTimeout(function () {
                    if (activeRoom && stomp.isConnected()) {
                        stomp.send('/app/support.typing', {
                            roomCode: activeRoom.roomCode,
                            senderRole: 'AGENT',
                            typing: false
                        });
                    }
                }, 1500);
            });
        }

        stomp.connect();
        loadRooms();
        refreshStats();
        loadProductsForMenu();
    });
})(window, document);
