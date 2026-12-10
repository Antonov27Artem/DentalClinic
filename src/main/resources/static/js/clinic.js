(() => {
    'use strict';

    document.querySelectorAll('[data-policy-input]').forEach(field => {
        const counter = field.form.querySelector('[data-policy-count]');
        function refresh(message) {
            const value = field.value;
            const valid = value === '' || /^[0-9]{16}$/.test(value);
            field.setCustomValidity(valid ? '' : 'Введите ровно 16 цифр от 0 до 9.');
            field.classList.toggle('is-invalid', !valid && value.length > 0);
            if (counter) {
                counter.textContent = `${value.length} / 16` + (message ? ` — ${message}` : value && !valid ? ' — требуется 16 цифр без пробелов' : value ? ' — формат верный' : '');
                counter.classList.toggle('text-danger', !!message || !valid);
                counter.classList.toggle('text-muted', !message && valid);
            }
        }
        function rejectInsert(event, inserted) {
            if (inserted == null || inserted === '') return;
            const next = field.value.slice(0, field.selectionStart) + inserted + field.value.slice(field.selectionEnd);
            if (!/^[0-9]*$/.test(inserted) || next.length > 16) {
                event.preventDefault();
                refresh('Допустимы только 16 цифр; ввод не выполнен');
            }
        }
        field.addEventListener('beforeinput', event => {
            if (event.inputType.startsWith('insert') && event.data != null) rejectInsert(event, event.data);
        });
        field.addEventListener('paste', event => rejectInsert(event, event.clipboardData?.getData('text')));
        field.addEventListener('drop', event => {
            event.preventDefault();
            refresh('Вставьте номер через клавиатуру');
        });
        field.addEventListener('input', () => refresh());
        refresh();
    });

    document.querySelectorAll('.password-visibility').forEach(button => {
        const field = document.getElementById(button.getAttribute('aria-controls'));
        if (!field) return;
        button.addEventListener('click', () => {
            const visible = field.type === 'password';
            field.type = visible ? 'text' : 'password';
            button.setAttribute('aria-pressed', String(visible));
            const label = visible ? 'Скрыть пароль' : 'Показать пароль';
            button.setAttribute('aria-label', label);
            button.title = label;
        });
    });

    document.querySelectorAll('.clinic-links').forEach(nav => {
        const path = location.pathname;
        const active = [...nav.querySelectorAll('a[href]')]
            .filter(a => path === a.pathname || (a.pathname !== '/' && path.startsWith(a.pathname + '/')))
            .sort((a, b) => b.pathname.length - a.pathname.length)[0];
        if (active) {
            active.classList.add('active');
            active.setAttribute('aria-current', 'page');
        }
    });

    document.querySelectorAll('[data-notifications]').forEach(menu => {
        const toggle = menu.querySelector('.notification-toggle');
        const count = menu.querySelector('.notification-count');
        const items = menu.querySelector('.notification-items');
        const read = menu.querySelector('.notification-read');
        const clear = menu.querySelector('.notification-clear');
        const status = menu.querySelector('.notification-footer');
        let busy = false;
        let unread = 0;
        let total = 0;
        function updateActions() {
            read.disabled = busy || unread === 0;
            clear.disabled = busy || total === 0;
        }

        function setCount(value) {
            unread = Math.max(0, Number(value) || 0);
            count.textContent = unread > 99 ? '99+' : String(unread);
            count.classList.toggle('d-none', unread === 0);
            toggle.setAttribute('aria-label', unread ? `Уведомления: непрочитанных ${unread}` : 'Уведомления');
            updateActions();
        }

        function empty(message) {
            const element = document.createElement('div');
            element.className = 'notification-empty';
            element.textContent = message;
            items.replaceChildren(element);
        }

        function render(data) {
            if (!Array.isArray(data.items)) throw new Error('Invalid response');
            total = data.items.length;
            setCount(data.unreadCount);
            items.replaceChildren();
            if (!data.items.length) {
                empty('Нет уведомлений');
                return;
            }
            for (const item of data.items) {
                const link = document.createElement('a');
                link.className = 'notification-entry' + (item.unread ? ' unread' : '');
                const url = new URL(item.url, location.origin);
                link.href = url.origin === location.origin ? url.href : '#';
                const dot = document.createElement('span');
                dot.className = 'notification-dot';
                dot.setAttribute('aria-hidden', 'true');
                const text = document.createElement('span');
                const title = document.createElement('strong');
                const detail = document.createElement('small');
                title.textContent = item.title;
                detail.textContent = item.detail;
                text.append(title, detail);
                link.append(dot, text);
                if (item.unread) {
                    link.addEventListener('click', async event => {
                        if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey || link.getAttribute('href') === '#') return;
                        event.preventDefault();
                        try {
                            await request(`${menu.dataset.readItem}/${encodeURIComponent(item.id)}/read`, postOptions());
                        } catch {
                            // Переход к записи доступен даже при временной ошибке обновления отметки.
                        }
                        location.assign(link.href);
                    });
                }
                items.append(link);
            }
        }

        async function request(url, options = {}) {
            const controller = new AbortController();
            const timeout = window.setTimeout(() => controller.abort(), 5000);
            try {
                const response = await fetch(url, {
                    credentials: 'same-origin', cache: 'no-store', ...options,
                    signal: controller.signal,
                    headers: {Accept: 'application/json', ...options.headers}
                });
                if (!response.ok || response.redirected) throw new Error('Request failed');
                return await response.json();
            } finally {
                window.clearTimeout(timeout);
            }
        }

        function postOptions() {
            const token = document.querySelector('meta[name="_csrf"]')?.content;
            const header = document.querySelector('meta[name="_csrf_header"]')?.content;
            if (!token || !header) throw new Error('Missing CSRF');
            return {method: 'POST', headers: {[header]: token}};
        }

        async function refresh() {
            if (busy) return;
            busy = true;
            updateActions();
            try {
                render(await request(menu.dataset.feed));
                status.textContent = '';
            } catch {
                total = 0;
                setCount(0);
                empty('Не удалось загрузить уведомления');
                status.textContent = 'Откройте панель повторно, чтобы обновить список.';
            } finally {
                busy = false;
                updateActions();
            }
        }

        read.addEventListener('click', async () => {
            if (busy || !unread) return;
            busy = true;
            updateActions();
            try {
                await request(menu.dataset.read, postOptions());
                render(await request(menu.dataset.feed));
                status.textContent = 'Уведомления отмечены прочитанными.';
                toggle.focus();
            } catch {
                status.textContent = 'Не удалось обновить уведомления. Повторите попытку.';
            } finally {
                busy = false;
                updateActions();
            }
        });

        clear.addEventListener('click', async () => {
            if (busy || !total) return;
            busy = true;
            updateActions();
            try {
                await request(menu.dataset.clear, postOptions());
                render(await request(menu.dataset.feed));
                status.textContent = 'Ваши уведомления очищены.';
                toggle.focus();
            } catch {
                status.textContent = 'Не удалось обновить уведомления. Повторите попытку.';
            } finally {
                busy = false;
                updateActions();
            }
        });

        toggle.addEventListener('show.bs.dropdown', refresh);
        menu.addEventListener('keydown', event => {
            if (event.key === 'Escape' && toggle.getAttribute('aria-expanded') === 'true') {
                event.preventDefault();
                bootstrap.Dropdown.getOrCreateInstance(toggle).hide();
                toggle.focus();
            }
        });
        refresh();
        window.setInterval(() => { if (!document.hidden) refresh(); }, 60000);
    });
})();
