(function ($) {
    'use strict';

    function escapeHtml(text) {
        if (text === null || text === undefined) return '';
        return String(text)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function showFeedback(type, message) {
        var box = $('#feedback');
        if (!box.length) return;
        box.removeClass('d-none alert-success alert-danger alert-warning alert-info')
            .addClass('alert alert-' + type)
            .html(message);
    }

    function setApiOutput(statusCode, payload) {
        var out = $('#apiResponseOutput');
        var badge = $('#apiStatusBadge');
        if (badge.length) {
            badge.removeClass('d-none text-bg-success text-bg-danger text-bg-warning text-bg-secondary');
            if (statusCode >= 200 && statusCode < 300) {
                badge.addClass('text-bg-success').text('HTTP ' + statusCode + ' OK');
            } else if (statusCode === 401 || statusCode === 403) {
                badge.addClass('text-bg-danger').text('HTTP ' + statusCode + (statusCode === 401 ? ' Unauthorized' : ' Forbidden'));
            } else if (statusCode >= 400) {
                badge.addClass('text-bg-warning').text('HTTP ' + statusCode);
            } else {
                badge.addClass('text-bg-secondary').text('HTTP ' + statusCode);
            }
        }
        if (out.length) {
            if (typeof payload === 'string') {
                out.text(payload);
            } else {
                out.text(JSON.stringify(payload, null, 2));
            }
        }
    }

    function parseProblemMessage(xhr, fallback) {
        if (xhr && xhr.responseJSON) {
            var json = xhr.responseJSON;
            return json.description || json.detail || json.message || json.title || fallback;
        }
        if (xhr && xhr.responseText) {
            try {
                var parsed = JSON.parse(xhr.responseText);
                return parsed.description || parsed.detail || parsed.message || fallback;
            } catch (e) {
                return xhr.responseText;
            }
        }
        return fallback;
    }

    function renderProfileUser(data) {
        if (!data) return;
        var fullName = data.fullName || data.username || 'Thành viên';
        $('#profile').text(fullName);
        $('#jwtUsernameDisplay').text('@' + (data.username || 'user'));
        $('#jwtEmailDisplay').text(data.email || 'Chưa cập nhật');
        $('#jwtRoleBadge').text(data.roleName || 'USER');
        $('#jwtCreatedAtDisplay').text(data.createdAt ? String(data.createdAt).replace('T', ' ').substring(0, 19) : '-');
        $('#jwtStatusDisplay')
            .text(data.enabled ? 'Đã xác thực qua Nimbus JWT' : 'Tài khoản bị khóa')
            .removeClass('text-danger text-success')
            .addClass(data.enabled ? 'text-success' : 'text-danger');

        var imgEl = document.getElementById('images');
        var initialsEl = document.getElementById('avatarInitials');
        if (imgEl && data.images) {
            imgEl.src = data.images;
            imgEl.style.display = 'block';
            if (initialsEl) initialsEl.style.display = 'none';
        } else if (initialsEl) {
            var letter = (data.username || fullName || 'U').charAt(0).toUpperCase();
            initialsEl.textContent = letter;
            initialsEl.style.display = 'inline';
            if (imgEl) imgEl.style.display = 'none';
        }
    }

    function renderAnonymousProfile() {
        $('#profile').text('Chưa đăng nhập JWT');
        $('#jwtUsernameDisplay').text('@guest');
        $('#jwtEmailDisplay').text('Chưa có token');
        $('#jwtRoleBadge').text('GUEST');
        $('#jwtCreatedAtDisplay').text('-');
        $('#jwtStatusDisplay')
            .text('Chưa có Bearer JWT')
            .removeClass('text-success')
            .addClass('text-danger');
        var imgEl = document.getElementById('images');
        var initialsEl = document.getElementById('avatarInitials');
        if (imgEl) imgEl.style.display = 'none';
        if (initialsEl) {
            initialsEl.textContent = '?';
            initialsEl.style.display = 'inline';
        }
    }

    function renderTokenInspector(token) {
        var rawBox = $('#jwtRawSegments');
        var verifyBadge = $('#nimbusVerifyBadge');
        var headerOut = $('#jwtHeaderJson');
        var claimsOut = $('#jwtClaimsJson');

        if (!token) {
            if (rawBox.length) {
                rawBox.html('<span class="text-muted">Chưa có JWT trong localStorage.token. Hãy đăng nhập ở thẻ bên trên để tạo token mới bằng Nimbus JOSE + JWT.</span>');
            }
            if (verifyBadge.length) {
                verifyBadge.removeClass('text-bg-success text-bg-danger').addClass('text-bg-secondary').text('Chưa có token');
            }
            if (headerOut.length) headerOut.text('{}');
            if (claimsOut.length) claimsOut.text('{}');
            return;
        }

        var parts = token.split('.');
        if (rawBox.length) {
            if (parts.length === 3) {
                rawBox.html(
                    '<span style="color:#dc2626;font-weight:600;">' + escapeHtml(parts[0]) + '</span>' +
                    '<span class="text-muted fw-bold">.</span>' +
                    '<span style="color:#7c3aed;font-weight:600;">' + escapeHtml(parts[1]) + '</span>' +
                    '<span class="text-muted fw-bold">.</span>' +
                    '<span style="color:#0284c7;font-weight:600;">' + escapeHtml(parts[2]) + '</span>'
                );
            } else {
                rawBox.text(token);
            }
        }

        $.ajax({
            type: 'POST',
            url: '/auth/inspect',
            dataType: 'json',
            contentType: 'application/json; charset=utf-8',
            data: JSON.stringify({ token: token }),
            success: function (info) {
                if (verifyBadge.length) {
                    verifyBadge.removeClass('text-bg-secondary text-bg-success text-bg-danger');
                    if (info.valid) {
                        verifyBadge.addClass('text-bg-success').text('Hợp lệ · ' + (info.algorithm || 'HS256'));
                    } else {
                        verifyBadge.addClass('text-bg-danger').text(info.error || 'Token không hợp lệ');
                    }
                }
                if (headerOut.length) {
                    headerOut.text(JSON.stringify(info.header || {}, null, 2));
                }
                if (claimsOut.length) {
                    claimsOut.text(JSON.stringify(info.claims || {}, null, 2));
                }
            },
            error: function (xhr) {
                if (verifyBadge.length) {
                    verifyBadge.removeClass('text-bg-secondary text-bg-success').addClass('text-bg-danger').text('Lỗi kiểm tra token');
                }
                if (headerOut.length) headerOut.text(parseProblemMessage(xhr, 'Không thể giải mã Header'));
            }
        });
    }

    function loadAuthenticatedProfile(showSuccessBanner) {
        var token = localStorage.getItem('token');
        renderTokenInspector(token);

        if (!token) {
            renderAnonymousProfile();
            showFeedback('info', '<i class="bi bi-info-circle-fill me-2"></i>Chưa có JWT trong <code>localStorage.token</code>. Vui lòng đăng nhập hoặc đăng ký tài khoản bên phải để lấy token từ Nimbus JOSE + JWT.');
            return;
        }

        $.ajax({
            type: 'GET',
            url: '/users/me',
            dataType: 'json',
            contentType: 'application/json; charset=utf-8',
            beforeSend: function (xhr) {
                if (localStorage.token) {
                    xhr.setRequestHeader('Authorization', 'Bearer ' + localStorage.token);
                }
            },
            success: function (data, textStatus, xhr) {
                renderProfileUser(data);
                setApiOutput(xhr.status || 200, data);
                if (showSuccessBanner) {
                    showFeedback('success', '<i class="bi bi-check-circle-fill me-2"></i>Xác thực thành công qua Nimbus Bearer JWT. Xin chào <strong>' + escapeHtml(data.fullName || data.username) + '</strong>.');
                } else {
                    showFeedback('success', '<i class="bi bi-shield-check me-2"></i>Đang đăng nhập bằng Stateless JWT qua <code>GET /users/me</code>.');
                }
            },
            error: function (xhr) {
                renderAnonymousProfile();
                var errMsg = parseProblemMessage(xhr, 'Sorry, you are not logged in.');
                setApiOutput(xhr.status || 401, xhr.responseJSON || errMsg);
                showFeedback('danger', '<i class="bi bi-exclamation-triangle-fill me-2"></i>Xác thực JWT thất bại · HTTP ' + (xhr.status || 401) + ': ' + escapeHtml(errMsg));
            }
        });
    }

    function resolveLoginInputs() {
        var jwtEmailEl = document.getElementById('jwtEmail');
        var jwtPassEl = document.getElementById('jwtPassword');
        if (jwtEmailEl && jwtPassEl) {
            return {
                login: jwtEmailEl.value.trim(),
                password: jwtPassEl.value
            };
        }
        var emailEl = document.getElementById('email') || document.getElementById('username');
        var passEl = document.getElementById('password');
        return {
            login: emailEl ? emailEl.value.trim() : '',
            password: passEl ? passEl.value : ''
        };
    }

    $(document).ready(function () {
        var isJwtProfilePage = document.getElementById('jwtProfileRoot') !== null;

        if (isJwtProfilePage) {
            loadAuthenticatedProfile(false);

            window.addEventListener('storage', function (event) {
                if (event.key === 'token' || event.key === null) {
                    loadAuthenticatedProfile(false);
                }
            });
        }

        // Ham dang xuat: xoa JWT va dong bo dang xuat session web de tranh loop redirect
        $('#logout').click(function () {
            try {
                localStorage.removeItem('token');
                localStorage.removeItem('tokenExpiresIn');
            } catch (e) {
            }
            $.ajax({
                type: 'POST',
                url: '/logout',
                complete: function () {
                    window.location.href = '/login?signedOut=1';
                }
            });
        });

        // Ham dang nhap AJAX sinh JWT
        $('#Login').click(function () {
            var creds = resolveLoginInputs();
            if (!creds.login || !creds.password) {
                var emptyMsg = 'Vui lòng nhập Email hoặc Username và Mật khẩu trước khi đăng nhập JWT.';
                if (isJwtProfilePage) {
                    showFeedback('warning', '<i class="bi bi-exclamation-circle-fill me-2"></i>' + emptyMsg);
                } else {
                    $('#jwtLoginAlert').removeClass('d-none alert-success').addClass('alert alert-warning').text(emptyMsg);
                }
                return;
            }

            var basicInfo = JSON.stringify({
                email: creds.login,
                password: creds.password
            });

            $.ajax({
                type: 'POST',
                url: '/auth/login',
                dataType: 'json',
                contentType: 'application/json; charset=utf-8',
                data: basicInfo,
                success: function (data, textStatus, xhr) {
                    localStorage.token = data.token;
                    localStorage.tokenExpiresIn = data.expiresIn;
                    if (isJwtProfilePage) {
                        setApiOutput(xhr.status || 200, data);
                        loadAuthenticatedProfile(true);
                    } else {
                        window.location.href = '/user/profile';
                    }
                },
                error: function (xhr) {
                    var msg = parseProblemMessage(xhr, 'Login Failed');
                    if (isJwtProfilePage) {
                        setApiOutput(xhr.status || 401, xhr.responseJSON || msg);
                        showFeedback('danger', '<i class="bi bi-x-circle-fill me-2"></i>Đăng nhập JWT thất bại · HTTP ' + (xhr.status || 401) + ': ' + escapeHtml(msg));
                    } else {
                        $('#jwtLoginAlert')
                            .removeClass('d-none alert-warning alert-success')
                            .addClass('alert alert-danger')
                            .text('Đăng nhập JWT thất bại: ' + msg);
                    }
                }
            });
        });

        // Dang ky nhanh qua POST /auth/signup
        $('#jwtSignupBtn').click(function () {
            var fullName = ($('#signupFullName').val() || '').trim();
            var email = ($('#signupEmail').val() || '').trim();
            var password = $('#signupPassword').val() || '';

            if (!fullName || !email || !password) {
                showFeedback('warning', '<i class="bi bi-exclamation-circle-fill me-2"></i>Vui lòng nhập đầy đủ Họ tên, Email và Mật khẩu để đăng ký API.');
                return;
            }

            $.ajax({
                type: 'POST',
                url: '/auth/signup',
                dataType: 'json',
                contentType: 'application/json; charset=utf-8',
                data: JSON.stringify({
                    fullName: fullName,
                    email: email,
                    password: password
                }),
                success: function (data, textStatus, xhr) {
                    setApiOutput(xhr.status || 200, data);
                    $('#jwtEmail').val(data.email || email);
                    $('#jwtPassword').val(password);
                    showFeedback('success', '<i class="bi bi-person-check-fill me-2"></i>Đăng ký tài khoản <strong>' + escapeHtml(data.email) + '</strong> thành công. Hãy bấm <strong>Đăng nhập lấy JWT</strong> để sinh token.');
                    var loginTabBtn = document.getElementById('tab-jwt-login');
                    if (loginTabBtn && window.bootstrap) {
                        window.bootstrap.Tab.getOrCreateInstance(loginTabBtn).show();
                    }
                },
                error: function (xhr) {
                    var msg = parseProblemMessage(xhr, 'Đăng ký thất bại');
                    setApiOutput(xhr.status || 400, xhr.responseJSON || msg);
                    showFeedback('danger', '<i class="bi bi-x-circle-fill me-2"></i>Đăng ký thất bại · HTTP ' + (xhr.status || 400) + ': ' + escapeHtml(msg));
                }
            });
        });

        // Nut test GET /users/me
        $('#btnFetchMe').click(function () {
            loadAuthenticatedProfile(true);
        });

        // Nut test GET /users/
        $('#btnFetchUsers').click(function () {
            $.ajax({
                type: 'GET',
                url: '/users/',
                dataType: 'json',
                beforeSend: function (xhr) {
                    if (localStorage.token) {
                        xhr.setRequestHeader('Authorization', 'Bearer ' + localStorage.token);
                    }
                },
                success: function (data, textStatus, xhr) {
                    setApiOutput(xhr.status || 200, data);
                    showFeedback('success', '<i class="bi bi-people-fill me-2"></i>Đã tải danh sách <strong>' + (Array.isArray(data) ? data.length : 0) + '</strong> tài khoản từ <code>GET /users/</code>.');
                },
                error: function (xhr) {
                    var msg = parseProblemMessage(xhr, 'Không thể truy cập /users/');
                    setApiOutput(xhr.status || 401, xhr.responseJSON || msg);
                    showFeedback('danger', '<i class="bi bi-shield-exclamation me-2"></i>Lỗi khi gọi <code>GET /users/</code> · HTTP ' + (xhr.status || 401) + ': ' + escapeHtml(msg));
                }
            });
        });

        // Nut test Invalid JWT -> 401 ProblemDetail
        $('#btnTestInvalidToken').click(function () {
            var fakeJwt = 'eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJoYWNrZXIifQ.invalidSignature';
            $.ajax({
                type: 'GET',
                url: '/users/me',
                dataType: 'json',
                beforeSend: function (xhr) {
                    xhr.setRequestHeader('Authorization', 'Bearer ' + fakeJwt);
                },
                success: function (data, textStatus, xhr) {
                    setApiOutput(xhr.status || 200, data);
                },
                error: function (xhr) {
                    var msg = parseProblemMessage(xhr, 'The JWT signature is invalid');
                    setApiOutput(xhr.status || 401, xhr.responseJSON || msg);
                    showFeedback('info', '<i class="bi bi-shield-lock-fill me-2"></i>Nimbus đã chặn token giả mạo · HTTP ' + (xhr.status || 401) + ': ' + escapeHtml(msg));
                }
            });
        });

        // Nut test No Token -> 401 ProblemDetail
        $('#btnTestNoToken').click(function () {
            $.ajax({
                type: 'GET',
                url: '/users/me',
                dataType: 'json',
                success: function (data, textStatus, xhr) {
                    setApiOutput(xhr.status || 200, data);
                },
                error: function (xhr) {
                    var msg = parseProblemMessage(xhr, 'Authentication token is missing');
                    setApiOutput(xhr.status || 401, xhr.responseJSON || msg);
                    showFeedback('info', '<i class="bi bi-shield-slash-fill me-2"></i>Spring Security đã chặn request thiếu Bearer token · HTTP ' + (xhr.status || 401) + ': ' + escapeHtml(msg));
                }
            });
        });

        // Copy token
        $('#btnCopyToken').click(function () {
            var token = localStorage.getItem('token');
            if (!token) {
                showFeedback('warning', '<i class="bi bi-clipboard-x me-2"></i>Chưa có JWT token để sao chép.');
                return;
            }
            if (navigator.clipboard && navigator.clipboard.writeText) {
                navigator.clipboard.writeText(token).then(function () {
                    showFeedback('success', '<i class="bi bi-clipboard-check-fill me-2"></i>Đã sao chép Bearer JWT vào clipboard.');
                });
            }
        });

        // Quick-fill demo accounts
        $('[data-demo-login]').click(function () {
            $('#jwtEmail').val($(this).data('demo-login'));
            $('#jwtPassword').val($(this).data('demo-pass'));
        });
    });
})(jQuery);
