const API_URL = '/api/employee';
const EMPLOYEE_SESSION_KEY = 'centralSysCurrentEmployee';

const ROLE_CONFIG = {
    TECNICO: {
        label: 'Técnico / Campo',
        badge: 'TECNICO',
        groups: ['personal de campo'],
        mainAction: 'Atender visitas técnicas',
        pages: ['dashboard', 'tareas', 'solicitudes'],
        processes: [],
        messages: [],
        canRespondRequests: false
    },
    OPERADOR: {
        label: 'Operador',
        badge: 'OPERADOR',
        groups: ['operación', 'supervisión', 'lecturas'],
        mainAction: 'Gestionar solicitudes de conexión',
        pages: ['dashboard', 'tareas', 'solicitudes', 'procesos', 'mensajes'],
        processes: [
            { key: 'nuevo_cliente_gas', title: 'Nuevo cliente de gas', description: 'Radica o reactiva el flujo de conexión de un nuevo usuario.' }
        ],
        messages: [
            { name: 'ContratoFirmado', label: 'Contrato firmado por el cliente' }
        ],
        canRespondRequests: true
    },
    FINANCIERO: {
        label: 'Encargado financiero',
        badge: 'FINANCIERO',
        groups: ['facturación', 'cartera'],
        mainAction: 'Facturación, pagos y cartera',
        pages: ['dashboard', 'tareas', 'solicitudes', 'procesos', 'mensajes'],
        processes: [
            { key: 'facturacion_servicio_gas', title: 'Facturación del servicio', description: 'Inicia el ciclo de lectura, validación y facturación.' },
            { key: 'suspension_reconexion_gas', title: 'Suspensión / reconexión', description: 'Gestiona mora, suspensión y posterior reconexión.' }
        ],
        messages: [
            { name: 'PagoRecibido', label: 'Pago recibido antes de suspensión' },
            { name: 'PagoConfirmado', label: 'Pago confirmado para reconexión' }
        ],
        canRespondRequests: true
    }
};

function getEmployee() {
    const raw = localStorage.getItem(EMPLOYEE_SESSION_KEY);
    if (!raw) return null;
    try { return JSON.parse(raw); } catch (e) { return null; }
}

function setEmployee(employee) {
    localStorage.setItem(EMPLOYEE_SESSION_KEY, JSON.stringify(employee));
}

function getRoleConfig(role) {
    return ROLE_CONFIG[(role || '').toUpperCase()] || ROLE_CONFIG.OPERADOR;
}

function checkEmployeeAuth() {
    if (!getEmployee()) {
        window.location.href = 'auth.html';
    }
}

function redirectLoggedEmployee() {
    if (getEmployee()) {
        window.location.href = 'dashboard.html';
    }
}

function logoutEmployee() {
    localStorage.removeItem(EMPLOYEE_SESSION_KEY);
    window.location.href = 'index.html';
}

function fillEmployeeLogin(username, password) {
    const userInput = document.getElementById('login-user');
    const passInput = document.getElementById('login-pass');
    if (userInput) userInput.value = username;
    if (passInput) passInput.value = password;
}

function initLoginPage() {
    redirectLoggedEmployee();
    const form = document.getElementById('employee-login-form');
    if (!form) return;
    form.addEventListener('submit', async (event) => {
        event.preventDefault();
        try {
            const payload = {
                username: document.getElementById('login-user').value.trim(),
                password: document.getElementById('login-pass').value.trim()
            };
            const session = await requestJson(`${API_URL}/auth/login`, {
                method: 'POST',
                body: JSON.stringify(payload)
            });
            setEmployee(session);
            window.location.href = 'dashboard.html';
        } catch (error) {
            showToast(error.message || 'No fue posible iniciar sesión.');
        }
    });
}

function renderLayout(activePage) {
    const employee = getEmployee();
    if (!employee) return;
    const config = getRoleConfig(employee.role);

    document.querySelectorAll('#employee-name-display').forEach(el => {
        el.textContent = `${employee.nombre} · ${employee.username} · ${config.label}`;
    });
    document.querySelectorAll('#employee-role-badge').forEach(el => {
        el.innerHTML = `<span class="badge ${config.badge}">${config.label}</span>`;
    });

    const sidebar = document.getElementById('main-sidebar');
    if (sidebar) {
        const items = [
            { page: 'dashboard', text: 'Tablero', href: 'dashboard.html', roles: ['TECNICO', 'OPERADOR', 'FINANCIERO'] },
            { page: 'tareas', text: 'Mis tareas', href: 'tareas.html', roles: ['TECNICO', 'OPERADOR', 'FINANCIERO'] },
            { page: 'solicitudes', text: 'Solicitudes de clientes', href: 'solicitudes.html', roles: ['TECNICO', 'OPERADOR', 'FINANCIERO'] },
            { page: 'procesos', text: 'Iniciar gestiones', href: 'procesos.html', roles: ['OPERADOR', 'FINANCIERO'] },
            { page: 'mensajes', text: 'Confirmaciones', href: 'mensajes.html', roles: ['OPERADOR', 'FINANCIERO'] }
        ];
        sidebar.innerHTML = `
            <ul>
                <li class="side-title">Menú de trabajo</li>
                ${items.filter(i => i.roles.includes(employee.role)).map(i => `
                    <li><a class="nav-btn ${activePage === i.page ? 'active' : ''}" href="${i.href}">${i.text}</a></li>
                `).join('')}
                <li class="side-title">Rol activo</li>
                <li><div class="role-card"><b>${escapeHtml(config.label)}</b><p class="muted">Áreas: ${config.groups.join(', ')}</p></div></li>
            </ul>`;
    }
}

function showToast(message) {
    const toast = document.getElementById('toast');
    if (!toast) return;
    toast.textContent = message;
    toast.classList.remove('hidden');
    setTimeout(() => toast.classList.add('hidden'), 3600);
}

function escapeHtml(value) {
    return String(value ?? '')
        .replaceAll('&', '&amp;')
        .replaceAll('<', '&lt;')
        .replaceAll('>', '&gt;')
        .replaceAll('"', '&quot;')
        .replaceAll("'", '&#039;');
}

function formatDate(value) {
    if (!value) return 'N/A';
    try { return new Date(value).toLocaleString(); } catch (e) { return value; }
}

function statusBadge(status) {
    const normalized = String(status || 'Sin estado')
        .toUpperCase()
        .normalize('NFD').replace(/[\u0300-\u036f]/g, '')
        .replaceAll(' ', '_');
    let cls = 'NEUTRAL';
    if (normalized.includes('RADICADA') || normalized.includes('PENDIENTE')) cls = 'PENDIENTE';
    if (normalized.includes('PROCESO') || normalized.includes('REVISION') || normalized.includes('ACTIVA')) cls = 'EN_PROCESO';
    if (normalized.includes('APROB') || normalized.includes('FINAL') || normalized.includes('COMPLET')) cls = 'COMPLETADO';
    if (normalized.includes('RECHAZ') || normalized.includes('ERROR') || normalized.includes('SUSPEND')) cls = 'ERROR';
    const display = String(status || 'Sin estado').replace(/BPM/gi, 'seguimiento').replaceAll('_', ' ');
    return `<span class="badge ${cls}">${escapeHtml(display)}</span>`;
}

function shortTrackingCode(value) {
    if (!value) return 'Pendiente';
    const text = String(value);
    return text.length > 12 ? `${text.slice(0, 8)}...${text.slice(-4)}` : text;
}

function friendlyManagementName(value) {
    const text = String(value || '').toLowerCase();
    if (text.includes('nuevo_cliente_gas')) return 'Nuevo cliente de gas';
    if (text.includes('inspeccion_instalacion_cliente')) return 'Inspección para nuevo cliente';
    if (text.includes('facturacion_servicio_gas')) return 'Facturación del servicio';
    if (text.includes('suspension_reconexion_gas')) return 'Suspensión o reconexión';
    if (text.includes('realizar_visita_tecnica')) return 'Visita técnica de mantenimiento';
    if (text.includes('gestionar_reportes_fallas')) return 'Reporte de falla';
    return 'Gestión interna';
}

async function requestJson(url, options = {}) {
    const session = getEmployee();
    const roleHeaders = session ? {
        'X-Employee-Role': session.role,
        'X-Employee-User': session.username
    } : {};
    const response = await fetch(url, {
        headers: { 'Content-Type': 'application/json', ...roleHeaders, ...(options.headers || {}) },
        ...options
    });
    let data = null;
    try { data = await response.json(); } catch (e) { data = null; }
    if (!response.ok) {
        throw new Error((data && data.message) || `Error HTTP ${response.status}`);
    }
    return data;
}

function numberValue(id, fallback = 0) {
    const el = document.getElementById(id);
    if (!el || el.value === '') return fallback;
    const parsed = Number(el.value);
    return Number.isFinite(parsed) ? parsed : fallback;
}

function camundaValue(variables, name, fallback = 'N/A') {
    if (!variables || !variables[name]) return fallback;
    const item = variables[name];
    return item && typeof item === 'object' && 'value' in item ? item.value : item;
}

function initDashboardPage() {
    const employee = getEmployee();
    const config = getRoleConfig(employee.role);
    document.getElementById('dashboard-role').textContent = config.label;
    document.getElementById('dashboard-groups').textContent = config.groups.join(', ');
    document.getElementById('dashboard-action').textContent = config.mainAction;

    const quick = document.getElementById('quick-actions');
    const cards = [
        { title: 'Atender tareas', text: 'Abrir bandeja filtrada por tu rol.', href: 'tareas.html', roles: ['TECNICO', 'OPERADOR', 'FINANCIERO'] },
        { title: 'Revisar solicitudes', text: 'Consultar radicados creados por clientes.', href: 'solicitudes.html', roles: ['TECNICO', 'OPERADOR', 'FINANCIERO'] },
        { title: 'Iniciar gestiones', text: 'Crear gestiones internas desde formularios.', href: 'procesos.html', roles: ['OPERADOR', 'FINANCIERO'] },
        { title: 'Registrar eventos', text: 'Confirmar pagos o contratos firmados.', href: 'mensajes.html', roles: ['OPERADOR', 'FINANCIERO'] }
    ];
    quick.innerHTML = cards.filter(c => c.roles.includes(employee.role)).map(c => `
        <div class="card">
            <h3>${c.title}</h3>
            <p class="muted">${c.text}</p>
            <a class="btn-primary mt-1" href="${c.href}">Abrir</a>
        </div>
    `).join('');
}

function initTasksPage() {
    loadTasks();
    const form = document.getElementById('task-attention-form');
    if (form) {
        form.addEventListener('submit', async (event) => {
            event.preventDefault();
            await completeCurrentTask();
        });
    }
}

async function loadTasks() {
    const employee = getEmployee();
    const tbody = document.getElementById('tasks-table-body');
    const empty = document.getElementById('tasks-empty');
    if (!tbody) return;
    tbody.innerHTML = `<tr><td colspan="6">Cargando tareas...</td></tr>`;
    empty?.classList.add('hidden');

    try {
        const tasks = await requestJson(`${API_URL}/tasks/role/${employee.role}?userId=${encodeURIComponent(employee.username)}`);
        if (!Array.isArray(tasks) || tasks.length === 0) {
            tbody.innerHTML = '';
            empty?.classList.remove('hidden');
            return;
        }
        window.currentCentralSysTasks = tasks;
        tbody.innerHTML = tasks.map((task, index) => `
            <tr>
                <td><b>${escapeHtml(task.name || 'Tarea sin nombre')}</b></td>
                <td>${escapeHtml(friendlyManagementName(task.processDefinitionId || task.processDefinitionKey))}<br><span class="muted">Seguimiento: ${escapeHtml(shortTrackingCode(task.processInstanceId))}</span></td>
                <td>${escapeHtml(task.assignee || 'Sin asignar')}</td>
                <td>${escapeHtml(task.visibleForGroup || 'N/A')}</td>
                <td>${formatDate(task.created)}</td>
                <td><button class="btn-action" onclick="openTaskModalByIndex(${index})">Atender</button></td>
            </tr>
        `).join('');
    } catch (error) {
        tbody.innerHTML = `<tr><td colspan="6">No fue posible consultar las tareas: ${escapeHtml(error.message)}</td></tr>`;
    }
}

function openTaskModalByIndex(index) {
    const task = (window.currentCentralSysTasks || [])[index];
    if (task) openTaskModal(task);
}

async function openTaskModal(task) {
    window.currentCentralSysTask = task;
    window.currentCentralSysTaskVariables = {};
    const modal = document.getElementById('task-modal');
    document.getElementById('task-id').value = task.id;
    document.getElementById('task-process-id').value = task.processInstanceId || '';
    document.getElementById('task-modal-subtitle').textContent = `${task.name || 'Tarea'} · Seguimiento ${shortTrackingCode(task.processInstanceId)}`;
    document.getElementById('role-task-fields').innerHTML = '<div class="card"><p class="muted">Preparando formulario...</p></div>';
    document.getElementById('task-variable-summary').innerHTML = '<div class="card"><p class="muted">Cargando datos del caso...</p></div>';
    modal.classList.remove('hidden');

    if (task.processInstanceId) {
        try {
            const variables = await requestJson(`${API_URL}/processes/${task.processInstanceId}/variables`);
            window.currentCentralSysTaskVariables = variables;
            document.getElementById('task-variable-summary').innerHTML = buildVariableSummary(variables);
        } catch (error) {
            window.currentCentralSysTaskVariables = {};
            document.getElementById('task-variable-summary').innerHTML = `<div class="card"><p class="muted">No se pudieron cargar los datos: ${escapeHtml(error.message)}</p></div>`;
        }
    }
    document.getElementById('role-task-fields').innerHTML = buildTaskFields(task);
}

function closeTaskModal() {
    document.getElementById('task-modal')?.classList.add('hidden');
}

function buildVariableSummary(variables) {
    const fields = [
        ['solicitudId', 'Solicitud'],
        ['clienteId', 'Cliente'],
        ['idContrato', 'Contrato'],
        ['tipoSolicitud', 'Tipo de solicitud'],
        ['direccion', 'Dirección'],
        ['consumo', 'Consumo'],
        ['tarifa', 'Tarifa'],
        ['diasMora', 'Días en mora'],
        ['montoDeuda', 'Deuda'],
        ['cargoConexion', 'Cargo de conexión']
    ];
    const cards = fields.map(([name, label]) => ({ label, value: camundaValue(variables, name, null) })).filter(x => x.value !== null);
    if (cards.length === 0) {
        return '<div class="card"><p class="muted">Este caso no tiene datos de negocio visibles.</p></div>';
    }
    return cards.map(c => `
        <div class="metric-card">
            <h3>${escapeHtml(c.label)}</h3>
            <div style="font-size:1.1rem;font-weight:700;word-break:break-word;">${escapeHtml(c.value)}</div>
        </div>
    `).join('');
}

function buildTaskFields(task) {
    const key = task.taskDefinitionKey || '';
    const name = (task.name || '').toLowerCase();
    const vars = window.currentCentralSysTaskVariables || {};

    if (key === 'Task_IC_Agendar' || name.includes('agendar inspección') || name.includes('agendar inspeccion')) {
        return `
            <div class="form-row">
                <div class="input-group"><label for="task-date">Fecha sugerida</label><input id="task-date" type="date"></div>
                <div class="input-group"><label for="task-reference">Franja horaria</label><input id="task-reference" value="08:00 - 12:00"></div>
                <div class="input-group"><label for="task-decision">Resultado</label><select id="task-decision"><option value="APROBADA">Agendar inspección</option><option value="RECHAZADA">No agendar</option></select></div>
            </div>
            <div class="input-group"><label for="task-observations">Observaciones</label><textarea id="task-observations">Inspección de instalación agendada.</textarea></div>
        `;
    }

    if (key === 'Task_NC_RevisarSolicitud' || key === 'Activity_1x78gig' || key === 'Activity_1wf78jo' || name.includes('revisar solicitud') || name.includes('solicitar instalación') || name.includes('solicitar instalacion') || name.includes('revisar de condiciones')) {
        return `
            <div class="form-row">
                <div class="input-group">
                    <label for="task-decision">Resultado de la revisión</label>
                    <select id="task-decision" required>
                        <option value="APROBADA">Aprobar y enviar a inspección de instalación</option>
                        <option value="REQUIERE_AJUSTE">Solicitar ajuste al cliente</option>
                        <option value="RECHAZADA">Rechazar solicitud</option>
                    </select>
                </div>
                <div class="input-group"><label for="task-cost">Costo base de conexión</label><input id="task-cost" type="number" value="${escapeHtml(camundaValue(vars, 'costoBase', 1200000))}"></div>
                <div class="input-group"><label for="task-estrato">Estrato</label><input id="task-estrato" type="number" value="${escapeHtml(camundaValue(vars, 'estrato', 3))}"></div>
            </div>
            <div class="form-row">
                <div class="input-group"><label for="task-distance">Distancia a red principal</label><input id="task-distance" type="number" value="${escapeHtml(camundaValue(vars, 'distanciaRed', 30))}"></div>
                <div class="input-group"><label for="task-security">Condiciones de seguridad</label>
                    <select id="task-security"><option value="Aceptables">Aceptables</option><option value="Optimas">Óptimas</option><option value="Deficientes">Deficientes</option></select>
                </div>
            </div>
            <div class="input-group"><label for="task-observations">Observaciones operativas</label><textarea id="task-observations">Solicitud revisada desde CentralSys.</textarea></div>
        `;
    }

    if (key === 'Task_VT_Realizar' || key === 'Task_IC_Inspeccionar' || key === 'Activity_00e1uu7' || key === 'Activity_0g0oi30' || key === 'Activity_1glsco9' || key === 'Activity_0vnt2b1' || key === 'Activity_05j5x6d' || key === 'Activity_0stc470' || name.includes('realizar visita técnica') || name.includes('validación de seguridad') || name.includes('validacion de seguridad') || name.includes('reportar falencias') || name.includes('corregir instalación') || name.includes('corregir instalacion') || name.includes('diagnosticar') || name.includes('diligenciar reporte')) {
        return `
            <div class="form-row">
                <div class="input-group">
                    <label for="task-decision">Resultado técnico</label>
                    <select id="task-decision" required>
                        <option value="APTO">Instalación apta</option>
                        <option value="NO_APTO">Instalación no apta</option>
                        <option value="REQUIERE_ADECUACION">Requiere adecuación</option>
                    </select>
                </div>
                <div class="input-group"><label for="task-pressure">Presión medida</label><input id="task-pressure" type="number" value="25"></div>
                <div class="input-group"><label for="task-flow">Caudal medido</label><input id="task-flow" type="number" value="12"></div>
            </div>
            <div class="form-row">
                <div class="input-group"><label for="task-temperature">Temperatura</label><input id="task-temperature" type="number" value="24"></div>
                <div class="input-group"><label for="task-reference">Código de visita</label><input id="task-reference" value="VIS-${Date.now()}"></div>
            </div>
            <div class="input-group"><label for="task-observations">Reporte de campo</label><textarea id="task-observations">Visita técnica atendida por personal de campo.</textarea></div>
        `;
    }

    if (key === 'Task_VT_Aprobar' || key === 'Task_IC_AprobarConcepto' || key === 'Activity_1pz3ljc' || key === 'Activity_1rq9s0j' || name.includes('aprobar reporte técnico') || name.includes('validar reparación') || name.includes('validar reparacion') || name.includes('validar tipo suspensión') || name.includes('validar tipo suspension')) {
        return `
            <div class="form-row">
                <div class="input-group">
                    <label for="task-decision">Aprobación del reporte técnico</label>
                    <select id="task-decision" required>
                        <option value="APROBADA">Aprobar reporte y generar orden</option>
                        <option value="RECHAZADA">Rechazar reporte técnico</option>
                    </select>
                </div>
                <div class="input-group"><label for="task-cost">Costo base confirmado</label><input id="task-cost" type="number" value="${escapeHtml(camundaValue(vars, 'costoBase', 1200000))}"></div>
                <div class="input-group"><label for="task-estrato">Estrato confirmado</label><input id="task-estrato" type="number" value="${escapeHtml(camundaValue(vars, 'estrato', 3))}"></div>
            </div>
            <div class="input-group"><label for="task-observations">Observaciones de supervisión</label><textarea id="task-observations">Reporte técnico aprobado desde CentralSys.</textarea></div>
        `;
    }

    if (key === 'Task_FAC_RegistrarLectura' || key === 'Activity_0r7wfma' || key === 'Activity_0kjt35z' || name.includes('lectura')) {
        return `
            <div class="form-row">
                <div class="input-group"><label for="task-consumption">Consumo medido</label><input id="task-consumption" type="number" value="${escapeHtml(camundaValue(vars, 'consumo', 120))}"></div>
                <div class="input-group"><label for="task-rate">Tarifa aplicada</label><input id="task-rate" type="number" value="${escapeHtml(camundaValue(vars, 'tarifa', 2100))}"></div>
                <div class="input-group"><label for="task-category">Categoría cliente</label>
                    <select id="task-category"><option>Residencial Básico</option><option selected>Residencial Medio</option><option>Alto Consumo</option></select>
                </div>
            </div>
            <div class="input-group"><label for="task-observations">Observaciones de lectura</label><textarea id="task-observations">Lectura registrada desde CentralSys.</textarea></div>
        `;
    }

    if (key === 'Task_FAC_Aprobar' || key === 'Activity_0yys6x3' || key === 'Activity_0ugerbt' || key === 'Activity_1ktp4tg' || name.includes('aprobar facturación') || name.includes('aprobar facturacion') || name.includes('facturacion manual') || name.includes('facturación manual') || name.includes('enviar factura') || name.includes('congelar servicio')) {
        return `
            <div class="form-row">
                <div class="input-group">
                    <label for="task-decision">Decisión de facturación</label>
                    <select id="task-decision" required>
                        <option value="APROBADA">Aprobar factura</option>
                        <option value="RECHAZADA">Rechazar factura</option>
                    </select>
                </div>
                <div class="input-group"><label for="task-amount">Valor factura</label><input id="task-amount" type="number" value="${escapeHtml(camundaValue(vars, 'valorFactura', camundaValue(vars, 'valorBaseFactura', 0)))}"></div>
                <div class="input-group"><label for="task-reference">Referencia financiera</label><input id="task-reference" value="FACT-${Date.now()}"></div>
            </div>
            <div class="input-group"><label for="task-observations">Observaciones financieras</label><textarea id="task-observations">Facturación revisada por el área financiera.</textarea></div>
        `;
    }

    if (key === 'Task_SUS_Confirmar' || key === 'Activity_0y09fv9' || key === 'Activity_18pot8y' || key === 'Activity_0rz6wof' || key === 'Activity_1k67waf' || name.includes('confirmar suspensión') || name.includes('confirmar suspension') || name.includes('ingresar datos mora') || name.includes('orden suspensión') || name.includes('orden suspension') || name.includes('notificar al cliente')) {
        return `
            <div class="form-row">
                <div class="input-group">
                    <label for="task-decision">Decisión de cartera</label>
                    <select id="task-decision" required>
                        <option value="APROBADA">Confirmar suspensión y esperar pago</option>
                        <option value="RECHAZADA">No suspender</option>
                    </select>
                </div>
                <div class="input-group"><label for="task-amount">Monto deuda</label><input id="task-amount" type="number" value="${escapeHtml(camundaValue(vars, 'montoDeuda', 120000))}"></div>
                <div class="input-group"><label for="task-reference">Referencia cartera</label><input id="task-reference" value="CART-${Date.now()}"></div>
            </div>
            <div class="input-group"><label for="task-observations">Observaciones de cartera</label><textarea id="task-observations">Caso de mora gestionado desde CentralSys.</textarea></div>
        `;
    }

    if (key === 'Task_SUS_Reconexion' || key === 'Activity_03uyqqo' || key === 'Activity_1j9we9p' || name.includes('reconexión') || name.includes('reconexion') || name.includes('renaudar')) {
        return `
            <div class="form-row">
                <div class="input-group">
                    <label for="task-decision">Resultado de reconexión</label>
                    <select id="task-decision" required>
                        <option value="APROBADA">Reconexión realizada</option>
                        <option value="RECHAZADA">Reconexión pendiente</option>
                    </select>
                </div>
                <div class="input-group"><label for="task-reference">Orden técnica</label><input id="task-reference" value="REC-${Date.now()}"></div>
            </div>
            <div class="input-group"><label for="task-observations">Observaciones de reconexión</label><textarea id="task-observations">Reconexión validada por personal de campo.</textarea></div>
        `;
    }

    return `
        <div class="form-row">
            <div class="input-group">
                <label for="task-decision">Decisión</label>
                <select id="task-decision" required>
                    <option value="APROBADA">Aprobada</option>
                    <option value="RECHAZADA">Rechazada</option>
                    <option value="REQUIERE_AJUSTE">Requiere ajuste</option>
                </select>
            </div>
            <div class="input-group"><label for="task-reference">Referencia</label><input id="task-reference" value="REF-${Date.now()}"></div>
        </div>
        <div class="input-group"><label for="task-observations">Observaciones</label><textarea id="task-observations">Tarea gestionada desde CentralSys.</textarea></div>
    `;
}

function buildTaskVariablesFromCurrentTask() {
    const employee = getEmployee();
    const task = window.currentCentralSysTask || {};
    const key = task.taskDefinitionKey || '';
    const vars = window.currentCentralSysTaskVariables || {};
    const decision = document.getElementById('task-decision')?.value || 'APROBADA';
    const observations = document.getElementById('task-observations')?.value || '';
    const approved = !decision.includes('RECHAZ') && !decision.includes('NO_APTO');

    const base = {
        solicitudId: Number(camundaValue(vars, 'solicitudId', 0)) || 0,
        clienteId: Number(camundaValue(vars, 'clienteId', 0)) || 0,
        idContrato: Number(camundaValue(vars, 'idContrato', 0)) || 0,
        rolFuncionario: employee.role,
        funcionarioResponsable: employee.username,
        observacionesCentralSys: observations,
        decisionCentralSys: decision,
        aprobado: approved
    };

    if (key === 'Task_IC_Agendar') {
        return {
            ...base,
            visitaAgendada: approved,
            solicitudAprobada: approved,
            fechaInspeccion: document.getElementById('task-date')?.value || '',
            franjaHoraria: document.getElementById('task-reference')?.value || '',
            clienteAcepta: true,
            cumple: approved
        };
    }

    if (key === 'Task_NC_RevisarSolicitud' || key === 'Activity_1x78gig' || key === 'Activity_1wf78jo' || key === 'Task_IC_Agendar') {
        return {
            ...base,
            solicitudAprobada: decision === 'APROBADA',
            requiereAjuste: decision === 'REQUIERE_AJUSTE',
            costoBase: numberValue('task-cost', 1200000),
            estrato: numberValue('task-estrato', 3),
            distanciaRed: numberValue('task-distance', 30),
            condicionesSeguridad: document.getElementById('task-security')?.value || 'Aceptables',
            clienteAcepta: true,
            cumple: approved
        };
    }
    if (key === 'Task_VT_Realizar' || key === 'Task_IC_Inspeccionar' || key === 'Activity_00e1uu7' || key === 'Activity_0g0oi30' || key === 'Activity_1glsco9' || key === 'Activity_0vnt2b1' || key === 'Activity_05j5x6d' || key === 'Activity_0stc470') {
        return {
            ...base,
            resultadoTecnico: decision,
            resultadoVisita: decision,
            cumple: decision !== 'NO_APTO',
            requiereAdecuacion: decision === 'REQUIERE_ADECUACION',
            presion: numberValue('task-pressure', 0),
            caudal: numberValue('task-flow', 0),
            temperatura: numberValue('task-temperature', 0),
            referenciaVisita: document.getElementById('task-reference')?.value || '',
            reparado: approved,
            suspendidoDesdeCentral: false,
            anomalia: decision === 'NO_APTO' ? 'emergencia' : 'leve'
        };
    }
    if (key === 'Task_VT_Aprobar' || key === 'Task_IC_AprobarConcepto' || key === 'Activity_1pz3ljc' || key === 'Activity_1rq9s0j') {
        return {
            ...base,
            reporteTecnicoAprobado: approved,
            visitaTecnicaAprobada: approved,
            inspeccionInstalacionApta: approved,
            cumple: approved,
            costoBase: numberValue('task-cost', Number(camundaValue(vars, 'costoBase', 1200000))),
            estrato: numberValue('task-estrato', Number(camundaValue(vars, 'estrato', 3)))
        };
    }
    if (key === 'Task_FAC_RegistrarLectura' || key === 'Activity_0r7wfma' || key === 'Activity_0kjt35z') {
        const consumo = numberValue('task-consumption', 120);
        const tarifa = numberValue('task-rate', 2100);
        return {
            ...base,
            consumo,
            tarifa,
            montoDeuda: consumo * tarifa,
            lecturaRegistrada: true,
            categoriaCliente: document.getElementById('task-category')?.value || 'Residencial Medio'
        };
    }
    if (key === 'Task_FAC_Aprobar' || key === 'Activity_0yys6x3' || key === 'Activity_0ugerbt' || key === 'Activity_1ktp4tg') {
        return {
            ...base,
            facturacionAprobada: approved,
            aprobacionFinanciera: decision,
            valorFactura: numberValue('task-amount', Number(camundaValue(vars, 'valorFactura', 0))),
            referenciaFactura: document.getElementById('task-reference')?.value || '',
            aprobarFactura: approved ? '' : 'Checked',
            facturaEnviada: approved
        };
    }
    if (key === 'Task_SUS_Confirmar' || key === 'Activity_0y09fv9' || key === 'Activity_18pot8y' || key === 'Activity_0rz6wof' || key === 'Activity_1k67waf') {
        return {
            ...base,
            suspensionConfirmada: approved,
            montoDeuda: numberValue('task-amount', Number(camundaValue(vars, 'montoDeuda', 0))),
            referenciaCartera: document.getElementById('task-reference')?.value || '',
            diasMora: numberValue('dias-mora', Number(camundaValue(vars, 'diasMora', 31))),
            notificacionMoraEnviada: true
        };
    }
    if (key === 'Task_SUS_Reconexion' || key === 'Activity_03uyqqo' || key === 'Activity_1j9we9p') {
        return {
            ...base,
            reconexionConfirmada: approved,
            referenciaOrdenTecnica: document.getElementById('task-reference')?.value || ''
        };
    }

    return {
        ...base,
        referencia: document.getElementById('task-reference')?.value || ''
    };
}

async function completeCurrentTask() {
    const employee = getEmployee();
    const taskId = document.getElementById('task-id').value;
    const variables = buildTaskVariablesFromCurrentTask();
    try {
        await requestJson(`${API_URL}/tasks/${taskId}/claim`, {
            method: 'POST',
            body: JSON.stringify({ userId: employee.username })
        });
    } catch (e) {
        // Puede estar ya reclamada por el mismo usuario o no permitir claim. Se intenta completar igualmente.
    }
    try {
        await requestJson(`${API_URL}/tasks/${taskId}/complete`, {
            method: 'POST',
            body: JSON.stringify(variables)
        });
        showToast('Tarea completada correctamente.');
        closeTaskModal();
        loadTasks();
    } catch (error) {
        showToast(error.message || 'No fue posible completar la tarea.');
    }
}

function initSolicitudesPage() {
    loadSolicitudes();
    const form = document.getElementById('request-response-form');
    if (form) {
        form.addEventListener('submit', async (event) => {
            event.preventDefault();
            await submitRequestResponse();
        });
    }
}

async function loadSolicitudes() {
    const employee = getEmployee();
    const config = getRoleConfig(employee.role);
    const tbody = document.getElementById('requests-table-body');
    const empty = document.getElementById('requests-empty');
    if (!tbody) return;
    tbody.innerHTML = '<tr><td colspan="8">Cargando solicitudes...</td></tr>';
    empty?.classList.add('hidden');
    try {
        const requests = await requestJson(`${API_URL}/solicitudes`);
        if (!Array.isArray(requests) || requests.length === 0) {
            tbody.innerHTML = '';
            empty?.classList.remove('hidden');
            return;
        }
        window.currentCentralSysRequests = requests;
        tbody.innerHTML = requests.map((req, index) => `
            <tr>
                <td>${escapeHtml(req.id)}</td>
                <td><b>${escapeHtml(req.tipo_solicitud || req.tipoSolicitud || 'N/A')}</b><br><span class="muted">${escapeHtml(req.descripcion || '')}</span></td>
                <td>${escapeHtml(req.id_cliente || req.idCliente || 'N/A')}</td>
                <td>${escapeHtml(req.id_contrato || req.idContrato || 'N/A')}</td>
                <td>${statusBadge(req.estado)}</td>
                <td>${escapeHtml(req.process_instance_id || req.processInstanceId || 'Sin seguimiento')}</td>
                <td>${escapeHtml(req.respuesta || 'Sin respuesta')}</td>
                <td>${config.canRespondRequests ? `<button class="btn-action" onclick="openRequestModalByIndex(${index})">Responder</button>` : '<span class="muted">Solo lectura</span>'}</td>
            </tr>
        `).join('');
    } catch (error) {
        tbody.innerHTML = `<tr><td colspan="8">No fue posible cargar solicitudes: ${escapeHtml(error.message)}</td></tr>`;
    }
}

function openRequestModalByIndex(index) {
    const req = (window.currentCentralSysRequests || [])[index];
    if (req) openRequestModal(req);
}

function openRequestModal(req) {
    const modal = document.getElementById('request-modal');
    document.getElementById('request-id').value = req.id;
    document.getElementById('request-modal-subtitle').textContent = `Solicitud ${req.id} · ${req.tipo_solicitud || req.tipoSolicitud || 'Tipo no indicado'}`;
    document.getElementById('request-response').value = req.respuesta || '';
    document.getElementById('request-observations').value = req.observaciones || '';
    modal.classList.remove('hidden');
}

function closeRequestModal() {
    document.getElementById('request-modal')?.classList.add('hidden');
}

async function submitRequestResponse() {
    const employee = getEmployee();
    const requestId = document.getElementById('request-id').value;
    const payload = {
        estado: document.getElementById('request-status').value,
        respuesta: document.getElementById('request-response').value,
        funcionarioResponsable: `${employee.username} (${employee.role})`,
        observaciones: document.getElementById('request-observations').value
    };
    try {
        await requestJson(`${API_URL}/solicitudes/${requestId}/responder`, {
            method: 'POST',
            body: JSON.stringify(payload)
        });
        showToast('Solicitud actualizada.');
        closeRequestModal();
        loadSolicitudes();
    } catch (error) {
        showToast(error.message || 'No fue posible responder la solicitud.');
    }
}

function initProcesosPage() {
    renderProcessCards();
    loadActiveProcesses();
    const form = document.getElementById('process-start-form');
    if (form) {
        form.addEventListener('submit', async (event) => {
            event.preventDefault();
            await startSelectedProcess();
        });
    }
}

function renderProcessCards() {
    const employee = getEmployee();
    const config = getRoleConfig(employee.role);
    const container = document.getElementById('process-cards');
    if (!container) return;
    if (!config.processes.length) {
        container.innerHTML = `<div class="empty-state">Tu rol no inicia gestiones. Atiende las tareas asignadas desde la bandeja.</div>`;
        return;
    }
    container.innerHTML = config.processes.map(process => `
        <div class="card">
            <h3>${escapeHtml(process.title)}</h3>
            <p class="muted">${escapeHtml(process.description)}</p>
            <button class="btn-primary mt-1" onclick="showProcessForm('${process.key}', '${escapeHtml(process.title)}')">Iniciar</button>
        </div>
    `).join('');
}

function showProcessForm(processKey, title) {
    document.getElementById('process-key').value = processKey;
    document.getElementById('process-form-title').textContent = title;
    document.getElementById('process-form-section').classList.remove('hidden');
}

function hideProcessForm() {
    document.getElementById('process-form-section')?.classList.add('hidden');
}

async function startSelectedProcess() {
    const employee = getEmployee();
    const processKey = document.getElementById('process-key').value;
    const variables = {
        iniciadoPor: employee.username,
        rolIniciador: employee.role,
        clienteId: numberValue('cliente-id', 1),
        idContrato: numberValue('contrato-id', 0),
        solicitudId: numberValue('solicitud-id', 0),
        descripcion: document.getElementById('process-description').value,
        consumo: numberValue('consumo', 120),
        tarifa: numberValue('tarifa', 2100),
        diasMora: numberValue('dias-mora', 31),
        montoDeuda: numberValue('consumo', 120) * numberValue('tarifa', 2100),
        distanciaRed: 30,
        condicionesSeguridad: 'Aceptables',
        costoBase: 1200000,
        estrato: 3
    };
    try {
        await requestJson(`${API_URL}/processes/${processKey}/start`, {
            method: 'POST',
            body: JSON.stringify(variables)
        });
        showToast('Gestión iniciada.');
        hideProcessForm();
        loadActiveProcesses();
    } catch (error) {
        showToast(error.message || 'No fue posible iniciar la gestión.');
    }
}

async function loadActiveProcesses() {
    const tbody = document.getElementById('active-processes-body');
    if (!tbody) return;
    tbody.innerHTML = '<tr><td colspan="4">Cargando gestiones activas...</td></tr>';
    try {
        const processes = await requestJson(`${API_URL}/processes`);
        if (!Array.isArray(processes) || processes.length === 0) {
            tbody.innerHTML = '<tr><td colspan="4">No hay gestiones activas.</td></tr>';
            return;
        }
        tbody.innerHTML = processes.map(p => `
            <tr>
                <td>${escapeHtml(shortTrackingCode(p.id))}</td>
                <td>${escapeHtml(friendlyManagementName(p.definitionId || p.processDefinitionId))}</td>
                <td>${escapeHtml(p.businessKey || 'Sin referencia')}</td>
                <td>${statusBadge(p.suspended ? 'Suspendido' : 'Activo')}</td>
            </tr>
        `).join('');
    } catch (error) {
        tbody.innerHTML = `<tr><td colspan="4">No fue posible consultar gestiones: ${escapeHtml(error.message)}</td></tr>`;
    }
}

function initMensajesPage() {
    const employee = getEmployee();
    const config = getRoleConfig(employee.role);
    const formSection = document.getElementById('message-form-section');
    const restricted = document.getElementById('message-restricted');
    const select = document.getElementById('message-name');

    if (!config.messages.length) {
        formSection?.classList.add('hidden');
        restricted?.classList.remove('hidden');
        return;
    }

    select.innerHTML = config.messages.map(msg => `<option value="${msg.name}">${msg.label}</option>`).join('');
    const form = document.getElementById('message-form');
    if (form) {
        form.addEventListener('submit', async (event) => {
            event.preventDefault();
            await correlateMessageFromForm();
        });
    }
}

async function correlateMessageFromForm() {
    const employee = getEmployee();
    const messageName = document.getElementById('message-name').value;
    const processId = document.getElementById('message-process-id').value.trim();
    const amount = numberValue('message-amount', 0);
    const variables = {
        confirmadoPor: employee.username,
        rolFuncionario: employee.role,
        referenciaEvento: document.getElementById('message-reference').value,
        valorEvento: amount,
        observacionesEvento: document.getElementById('message-observations').value,
        pagoRecibido: messageName === 'PagoRecibido',
        pagoConfirmado: messageName === 'PagoConfirmado',
        contratoFirmado: messageName === 'ContratoFirmado'
    };
    try {
        const result = await requestJson(`${API_URL}/messages/${messageName}?processInstanceId=${encodeURIComponent(processId)}`, {
            method: 'POST',
            body: JSON.stringify(variables)
        });
        document.getElementById('message-result').textContent = 'Confirmación registrada correctamente.';
        showToast('Confirmación registrada.');
    } catch (error) {
        document.getElementById('message-result').textContent = error.message;
        showToast(error.message || 'No fue posible registrar la confirmación.');
    }
}
