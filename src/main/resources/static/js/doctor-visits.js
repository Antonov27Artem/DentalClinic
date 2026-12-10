(() => {
    const rows = document.getElementById('visitRows');
    if (!rows) return;
    let busy = false;

    async function refresh() {
        if (busy || document.hidden) return;
        busy = true;
        try {
            const response = await fetch(rows.dataset.url, {cache: 'no-store', signal: AbortSignal.timeout(12000)});
            if (!response.ok || response.redirected) return;
            // Parse the table fragment in table context so the browser retains its rows.
            const table = document.createElement('table');
            table.innerHTML = await response.text();
            const updated = table.querySelector('#visitRows');
            if (!updated) return;
            const existing = new Map(Array.from(rows.rows, row => [row.dataset.id, row]));
            Array.from(updated.rows).forEach((next, index) => {
                let current = existing.get(next.dataset.id);
                existing.delete(next.dataset.id);
                if (!current || current.textContent !== next.textContent) {
                    if (current) current.replaceWith(next);
                    current = next;
                }
                if (rows.rows[index] !== current) rows.insertBefore(current, rows.rows[index] || null);
            });
            existing.forEach(row => row.remove());
        } catch {
            // Keep the last confirmed state and retry on the next refresh.
        } finally {
            busy = false;
        }
    }
    window.setInterval(refresh, 15000);
    document.addEventListener('visibilitychange', refresh);
})();
