(() => {
    const slots = Array.from(document.querySelector('#availableSlots').content.children, el => el.dataset);
    const doctorSelect = document.querySelector('#bookDoctor');
    const patientInput = document.querySelector('#patient');
    const patientId = document.querySelector('#patientId');
    const patientOptions = [...document.querySelector('#patientSuggestions').options];
    const normalize = value => value.trim().replace(/\s+/g, ' ').toLocaleLowerCase('ru');
    function resolvePatient() {
        const value = normalize(patientInput.value);
        const exact = patientOptions.filter(option => normalize(option.value) === value);
        const matches = exact.length ? exact : patientOptions.filter(option => normalize(option.dataset.name) === value);
        patientId.value = matches.length === 1 ? matches[0].dataset.id : '';
        patientInput.setCustomValidity(!value || patientId.value ? '' : 'Выберите пациента из подсказок. При совпадении ФИО уточните номер пациента.');
    }
    patientInput.addEventListener('input', resolvePatient);
    patientInput.addEventListener('change', resolvePatient);
    resolvePatient();

    const monthFormat = new Intl.DateTimeFormat('ru-RU', {month: 'long', year: 'numeric'});
    const dayFormat = new Intl.DateTimeFormat('ru-RU', {day: 'numeric', month: 'long', year: 'numeric'});
    function dateKey(day) {
        return [day.getFullYear(), String(day.getMonth() + 1).padStart(2, '0'), String(day.getDate()).padStart(2, '0')].join('-');
    }

    function buildPicker(form) {
        const days = form.querySelector('.patient-calendar-days');
        const times = form.querySelector('.slot-grid');
        const field = form.elements.slotId;
        const submit = form.querySelector('button:not([type]),button[type="submit"]');
        const hint = form.querySelector('[data-hint]');
        const caption = form.querySelector('[data-caption]');
        let month, doctorId;
        const dates = new Map();

        function clearTime() {
            times.replaceChildren();
            field.value = '';
            submit.disabled = true;
        }

        function selectDay(button, key, day) {
            clearTime();
            const previous = days.querySelector('.selected');
            previous?.classList.remove('selected');
            previous?.setAttribute('aria-pressed', 'false');
            button.classList.add('selected');
            button.setAttribute('aria-pressed', 'true');
            hint.textContent = dayFormat.format(day) + ' — выберите время';
            for (const slot of dates.get(key)) {
                const tile = document.createElement('button');
                tile.type = 'button';
                tile.className = 'time-tile';
                tile.textContent = slot.time + ' – ' + slot.end;
                tile.setAttribute('aria-pressed', 'false');
                tile.addEventListener('click', () => {
                    const old = times.querySelector('.is-selected');
                    old?.classList.remove('is-selected');
                    old?.setAttribute('aria-pressed', 'false');
                    tile.classList.add('is-selected');
                    tile.setAttribute('aria-pressed', 'true');
                    field.value = slot.id;
                    submit.disabled = false;
                });
                times.append(tile);
            }
        }

        function render() {
            clearTime();
            days.replaceChildren();
            caption.textContent = monthFormat.format(month);

            const offset = (month.getDay() + 6) % 7;
            let hasFree = false;
            for (let i = 0; i < 42; i++) {
                const day = new Date(month.getFullYear(), month.getMonth(), 1 + i - offset);
                const key = dateKey(day);
                const button = document.createElement('button');
                button.type = 'button';
                button.className = 'patient-day';
                button.textContent = day.getDate();
                const outside = day.getMonth() !== month.getMonth();
                button.classList.toggle('outside', outside);
                button.disabled = outside || !dates.has(key);
                button.setAttribute('aria-label', dayFormat.format(day));
                button.setAttribute('aria-pressed', 'false');
                if (!button.disabled) {
                    hasFree = true;
                    button.classList.add('has-free');
                    button.dataset.count = dates.get(key).length;
                    button.setAttribute('aria-label', dayFormat.format(day) + ', свободных интервалов: ' + button.dataset.count);
                    button.addEventListener('click', () => selectDay(button, key, day));
                }
                days.append(button);
            }
            hint.textContent = !doctorId ? 'Сначала выберите врача.' : hasFree ? 'Выберите дату со свободным временем.' : 'В этом месяце свободных интервалов нет.';
        }

        for (const arrow of form.querySelectorAll('[data-month]')) {
            arrow.addEventListener('click', () => {
                const delta = Number(arrow.dataset.month);
                days.dataset.slide = delta > 0 ? 'forward' : 'back';
                month = new Date(month.getFullYear(), month.getMonth() + delta, 1);
                render();
            });
        }
        form.addEventListener('submit', event => { if (!field.value) event.preventDefault(); });

        return function chooseDoctor(id) {
            doctorId = id;
            dates.clear();
            for (const slot of slots) {
                if (slot.doctor !== id) continue;
                if (!dates.has(slot.date)) dates.set(slot.date, []);
                dates.get(slot.date).push(slot);
            }
            const keys = [...dates.keys()].sort();
            const today = form.closest('.reception').dataset.today;
            function startOfMonth(key) { return new Date(key.slice(0, 7) + '-01T00:00:00'); }
            month = startOfMonth(keys[0] || today);
            delete days.dataset.slide;
            render();

        };
    }

    const bookForm = document.querySelector('#receptionBook');
    bookForm.addEventListener('submit', event => {
        resolvePatient();
        if (!patientId.value) { event.preventDefault(); patientInput.reportValidity(); }
    });
    const book = buildPicker(bookForm);
    doctorSelect.addEventListener('change', () => book(doctorSelect.value));
    book(doctorSelect.value);

    const moveForm = document.querySelector('#moveForm');
    const move = buildPicker(moveForm);
    const panel = document.querySelector('#movePanel');
    const layout = document.querySelector('#visitLayout');
    let opener;
    const wide = window.matchMedia('(min-width: 992px)');
    function positionMove() {
        if (!opener || panel.hidden) return;
        if (wide.matches) {
            if (panel.parentElement !== layout) layout.append(panel);
            // Measure after the two-column layout has been applied.
            panel.style.marginTop = `${opener.getBoundingClientRect().top - layout.getBoundingClientRect().top}px`;
        } else {
            panel.style.marginTop = '';
            const cell = opener.closest('td');
            if (panel.parentElement !== cell) cell.append(panel);
        }
    }
    const observer = new ResizeObserver(positionMove);
    observer.observe(layout.querySelector('.visit-list'));
    wide.addEventListener('change', positionMove);
    window.addEventListener('resize', positionMove);
    function closeMove() {
        if (!opener) return;
        panel.hidden = true;
        layout.append(panel);
        panel.style.marginTop = '';
        layout.classList.remove('is-moving');
        opener.setAttribute('aria-expanded', 'false');
        opener.focus();
        opener = null;
    }
    for (const button of layout.querySelectorAll('[data-move]')) {
        button.addEventListener('click', () => {
            if (button === opener) return closeMove();
            opener?.setAttribute('aria-expanded', 'false');
            opener = button;
            opener.setAttribute('aria-expanded', 'true');
            moveForm.action = button.dataset.move;
            document.querySelector('#moveContext').textContent = button.dataset.context;
            panel.hidden = false;
            layout.classList.add('is-moving');
            move(button.dataset.doctor);
            positionMove();
            document.querySelector('#moveTitle').focus({preventScroll: true});
        });
    }
    document.querySelector('#closeMove').addEventListener('click', closeMove);
    panel.addEventListener('keydown', event => { if (event.key === 'Escape') closeMove(); });
})();
