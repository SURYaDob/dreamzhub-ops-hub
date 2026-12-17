const state = {
  token: localStorage.getItem('ops_token') || null,
  user: null,
  currentView: 'dashboard',
  products: [],
  customers: [],
  users: [],
  ordersPage: 0,
};

const $ = (sel) => document.querySelector(sel);
const $$ = (sel) => Array.from(document.querySelectorAll(sel));

function money(value) {
  if (value === null || value === undefined) return '-';
  const num = Number(value);
  if (Number.isNaN(num)) return value;
  return 'Rs.' + num.toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function esc(value) {
  if (value === null || value === undefined) return '';
  return String(value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function toast(message, type = 'info') {
  const root = $('#toast-root');
  const el = document.createElement('div');
  el.className = 'toast ' + type;
  el.textContent = message;
  root.appendChild(el);
  setTimeout(() => el.remove(), 3200);
}

async function api(path, options = {}) {
  const headers = Object.assign({ 'Content-Type': 'application/json' }, options.headers || {});
  if (state.token) headers['Authorization'] = 'Bearer ' + state.token;
  const response = await fetch(path, Object.assign({}, options, { headers }));
  if (response.status === 401) {
    logout();
    throw new Error('Session expired. Please sign in again.');
  }
  if (response.status === 204) return null;
  const text = await response.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (e) { data = text; }
  if (!response.ok) {
    const message = (data && data.message) ? data.message : ('Request failed (' + response.status + ')');
    throw new Error(message);
  }
  return data;
}

function logout() {
  state.token = null;
  state.user = null;
  localStorage.removeItem('ops_token');
  showLogin();
}

function showLogin() {
  $('#login-screen').classList.remove('hidden');
  $('#app-shell').classList.add('hidden');
}

function showApp() {
  $('#login-screen').classList.add('hidden');
  $('#app-shell').classList.remove('hidden');
  $('#current-user-name').textContent = state.user.name;
  $('#current-user-role').textContent = state.user.role;
  $$('.admin-only').forEach((el) => {
    el.style.display = state.user.role === 'ADMIN' ? '' : 'none';
  });
  if (state.user.role !== 'ADMIN' && state.currentView === 'audit') {
    state.currentView = 'dashboard';
  }
  setView(state.currentView);
}

function setView(name) {
  state.currentView = name;
  $$('.view').forEach((v) => v.classList.remove('active'));
  const view = $('#view-' + name);
  if (view) view.classList.add('active');
  $$('.nav-item').forEach((n) => n.classList.toggle('active', n.dataset.view === name));
  const titles = {
    dashboard: 'Dashboard', orders: 'Orders', returns: 'Returns', products: 'Products',
    customers: 'Customers', tickets: 'Support tickets',   audit: 'Audit log',
  recon: 'Reconciliation',
  };
  $('#view-title').textContent = titles[name] || name;
  loadView(name);
}

async function loadView(name) {
  try {
    if (name === 'dashboard') await loadDashboard();
    else if (name === 'orders') await loadOrders();
    else if (name === 'returns') await loadReturns();
    else if (name === 'products') await loadProducts();
    else if (name === 'customers') await loadCustomers();
    else if (name === 'tickets') await loadTickets();
    else if (name === 'audit') await loadAudit();
    else if (name === 'recon') await loadRecon();
  } catch (err) {
    toast(err.message, 'error');
  }
}

/* ---------- Login ---------- */
$('#login-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  const email = $('#login-email').value.trim();
  const password = $('#login-password').value;
  $('#login-error').textContent = '';
  try {
    const data = await fetch('/api/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, password }),
    }).then(async (r) => {
      const t = await r.text();
      const d = t ? JSON.parse(t) : null;
      if (!r.ok) throw new Error((d && d.message) || 'Login failed');
      return d;
    });
    state.token = data.token;
    state.user = data.user;
    localStorage.setItem('ops_token', state.token);
    showApp();
  } catch (err) {
    $('#login-error').textContent = err.message;
  }
});

$$('[data-demo]').forEach((btn) => {
  btn.addEventListener('click', () => {
    $('#login-email').value = btn.dataset.demo;
    $('#login-password').value = 'Password@123';
  });
});

$('#logout-btn').addEventListener('click', logout);

/* ---------- Navigation ---------- */
$$('.nav-item').forEach((btn) => {
  btn.addEventListener('click', () => setView(btn.dataset.view));
});

/* ---------- Dashboard ---------- */
async function loadDashboard() {
  const data = await api('/api/dashboard/summary');
  const kpis = [
    { label: 'Total orders', value: data.totalOrders, sub: data.todayOrders + ' today' },
    { label: 'Revenue', value: money(data.totalRevenue), sub: 'Paid orders' },
    { label: 'Pending COD', value: money(data.pendingCodAmount), sub: data.pendingCodOrders + ' orders' },
    { label: 'Low stock', value: data.lowStockCount, sub: 'Items below threshold' },
    { label: 'Open tickets', value: data.openTickets, sub: 'Needs attention' },
    { label: 'Pending returns', value: data.pendingReturns, sub: 'Return rate ' + data.returnRate + '%' },
  ];
  $('#kpi-grid').innerHTML = kpis.map((k) => `
    <div class="kpi-card">
      <div class="kpi-label">${esc(k.label)}</div>
      <div class="kpi-value">${esc(k.value)}</div>
      <div class="kpi-sub">${esc(k.sub)}</div>
    </div>
  `).join('');

  // revenue bar chart
  const maxRev = Math.max(1, ...data.revenueLast7Days.map((d) => Number(d.revenue)));
  $('#revenue-chart').innerHTML = data.revenueLast7Days.map((d) => {
    const height = Math.max(2, (Number(d.revenue) / maxRev) * 140);
    const label = d.date.slice(5);
    return `<div class="bar-col">
      <div class="bar-value">${Number(d.revenue) > 0 ? money(d.revenue).replace('Rs.', '') : ''}</div>
      <div class="bar" style="height:${height}px"></div>
      <div class="bar-label">${esc(label)}</div>
    </div>`;
  }).join('');

  // status breakdown
  const total = Object.values(data.orderStatusCounts).reduce((a, b) => a + b, 0) || 1;
  $('#status-breakdown').innerHTML = Object.entries(data.orderStatusCounts).map(([status, count]) => {
    const pct = (count / total) * 100;
    return `<div class="status-row">
      <div class="label"><span class="pill pill-${status}">${status}</span></div>
      <div class="bar-bg"><div class="bar-fill" style="width:${pct}%"></div></div>
      <div class="count">${count}</div>
    </div>`;
  }).join('');

  // low stock
  if (!data.lowStockProducts.length) {
    $('#low-stock-list').innerHTML = '<div class="empty">No low stock items.</div>';
  } else {
    $('#low-stock-list').innerHTML = data.lowStockProducts.map((p) => `
      <div class="status-row">
        <div class="label">${esc(p.name)}</div>
        <div class="bar-bg"><div class="bar-fill" style="width:${Math.min(100, (p.stock / Math.max(1, p.lowStockThreshold)) * 100)}%; background: var(--danger);"></div></div>
        <div class="count low-stock">${p.stock}</div>
      </div>
    `).join('');
  }

  // top products
  if (!data.topProducts.length) {
    $('#top-products-list').innerHTML = '<div class="empty">No sales yet.</div>';
  } else {
    $('#top-products-list').innerHTML = '<table class="data-table"><thead><tr><th>Product</th><th>Qty</th><th>Revenue</th></tr></thead><tbody>' +
      data.topProducts.map((p) => `<tr><td>${esc(p.productName)}</td><td>${p.quantitySold}</td><td>${money(p.revenue)}</td></tr>`).join('') +
      '</tbody></table>';
  }
}

/* ---------- Orders ---------- */
let ordersState = { page: 0, status: '', payment: '', q: '' };

async function loadOrders() {
  const params = new URLSearchParams();
  params.set('page', ordersState.page);
  params.set('size', '20');
  if (ordersState.status) params.set('status', ordersState.status);
  if (ordersState.payment) params.set('paymentStatus', ordersState.payment);
  if (ordersState.q) params.set('q', ordersState.q);
  const data = await api('/api/orders?' + params.toString());
  const tbody = $('#orders-tbody');
  if (!data.content.length) {
    tbody.innerHTML = '<tr><td colspan="7" class="empty">No orders found.</td></tr>';
  } else {
    tbody.innerHTML = data.content.map((o) => `
      <tr>
        <td><a class="link-btn" onclick="viewOrder(${o.id})">${esc(o.orderNumber)}</a></td>
        <td>${esc(o.customerName)}<br><span class="muted">${esc(o.customerCity)}</span></td>
        <td>${o.itemCount}</td>
        <td>${money(o.totalAmount)}</td>
        <td><span class="pill pill-${o.paymentStatus}">${o.paymentStatus}</span><br><span class="muted">${o.paymentMethod}</span></td>
        <td><span class="pill pill-${o.status}">${o.status}</span></td>
        <td>${new Date(o.createdAt).toLocaleDateString()}</td>
      </tr>
    `).join('');
  }
  $('#orders-pagination').innerHTML = `Page ${data.page + 1} of ${Math.max(1, data.totalPages)} &middot; ${data.totalElements} orders
    <button class="btn btn-ghost" ${data.page === 0 ? 'disabled' : ''} onclick="ordersPrev()">Prev</button>
    <button class="btn btn-ghost" ${data.page + 1 >= data.totalPages ? 'disabled' : ''} onclick="ordersNext()">Next</button>`;
}

function ordersPrev() { if (ordersState.page > 0) { ordersState.page--; loadOrders(); } }
function ordersNext() { ordersState.page++; loadOrders(); }
window.ordersPrev = ordersPrev;
window.ordersNext = ordersNext;

$('#order-search').addEventListener('input', (e) => { ordersState.q = e.target.value; ordersState.page = 0; loadOrders(); });
$('#order-status-filter').addEventListener('change', (e) => { ordersState.status = e.target.value; ordersState.page = 0; loadOrders(); });
$('#order-payment-filter').addEventListener('change', (e) => { ordersState.payment = e.target.value; ordersState.page = 0; loadOrders(); });

async function viewOrder(id) {
  const order = await api('/api/orders/' + id);
  const statusButtons = [];
  if (order.status === 'PLACED') {
    statusButtons.push({ label: 'Pack', status: 'PACKED', cls: 'btn-warning' });
    statusButtons.push({ label: 'Cancel', status: 'CANCELLED', cls: 'btn-danger' });
  } else if (order.status === 'PACKED') {
    statusButtons.push({ label: 'Ship', status: 'SHIPPED', cls: 'btn-primary', needsCourier: true });
    statusButtons.push({ label: 'Cancel', status: 'CANCELLED', cls: 'btn-danger' });
  } else if (order.status === 'SHIPPED') {
    statusButtons.push({ label: 'Deliver', status: 'DELIVERED', cls: 'btn-success' });
  }
  const itemsHtml = order.items.map((i) => `
    <tr><td>${esc(i.productName)}<br><span class="muted">${esc(i.sku)}</span></td>
    <td>${i.quantity}</td><td>${money(i.unitPrice)}</td><td>${money(i.lineTotal)}</td></tr>
  `).join('');
  const buttonsHtml = statusButtons.map((b) => {
    if (b.needsCourier) {
      return `<button class="btn ${b.cls}" onclick="shipOrder(${order.id})">${b.label}</button>`;
    }
    return `<button class="btn ${b.cls}" onclick="updateOrderStatus(${order.id}, '${b.status}')">${b.label}</button>`;
  }).join('');
  const canReturn = order.status === 'DELIVERED';
  const body = `
    <div class="grid-2">
      <div>
        <h4>Order ${esc(order.orderNumber)}</h4>
        <p><strong>Customer:</strong> ${esc(order.customerName)} (${esc(order.customerPhone)})</p>
        <p><strong>City:</strong> ${esc(order.customerCity)}</p>
        <p><strong>Status:</strong> <span class="pill pill-${order.status}">${order.status}</span></p>
        <p><strong>Payment:</strong> ${order.paymentMethod} &middot; <span class="pill pill-${order.paymentStatus}">${order.paymentStatus}</span></p>
        <p><strong>Total:</strong> ${money(order.totalAmount)} (subtotal ${money(order.subtotal)} + shipping ${money(order.shippingFee)})</p>
        ${order.courier ? `<p><strong>Courier:</strong> ${esc(order.courier)} &middot; ${esc(order.trackingNumber)}</p>` : ''}
        ${order.notes ? `<p><strong>Notes:</strong> ${esc(order.notes)}</p>` : ''}
      </div>
      <div>
        <h4>Timeline</h4>
        <p class="muted">Placed: ${new Date(order.createdAt).toLocaleString()}</p>
        ${order.packedAt ? `<p class="muted">Packed: ${new Date(order.packedAt).toLocaleString()}</p>` : ''}
        ${order.shippedAt ? `<p class="muted">Shipped: ${new Date(order.shippedAt).toLocaleString()}</p>` : ''}
        ${order.deliveredAt ? `<p class="muted">Delivered: ${new Date(order.deliveredAt).toLocaleString()}</p>` : ''}
        ${order.cancelledAt ? `<p class="muted">Cancelled: ${new Date(order.cancelledAt).toLocaleString()}</p>` : ''}
      </div>
    </div>
    <table class="data-table" style="margin-top:12px;">
      <thead><tr><th>Product</th><th>Qty</th><th>Unit</th><th>Line</th></tr></thead>
      <tbody>${itemsHtml}</tbody>
    </table>
    <div class="modal-actions">
      ${buttonsHtml}
      ${canReturn ? `<button class="btn btn-ghost" onclick="openReturnForOrder(${order.id})">Request return</button>` : ''}
      <button class="btn btn-ghost" onclick="closeModal()">Close</button>
    </div>
  `;
  openModal('Order details', body);
}
window.viewOrder = viewOrder;

async function updateOrderStatus(id, status) {
  try {
    await api('/api/orders/' + id + '/status', {
      method: 'PATCH',
      body: JSON.stringify({ status }),
    });
    toast('Order updated to ' + status, 'success');
    closeModal();
    loadOrders();
    loadDashboard();
  } catch (err) { toast(err.message, 'error'); }
}
window.updateOrderStatus = updateOrderStatus;

async function shipOrder(id) {
  const courier = prompt('Courier name');
  if (!courier) return;
  const tracking = prompt('Tracking number');
  if (!tracking) return;
  try {
    await api('/api/orders/' + id + '/status', {
      method: 'PATCH',
      body: JSON.stringify({ status: 'SHIPPED', courier, trackingNumber: tracking }),
    });
    toast('Order shipped', 'success');
    closeModal();
    loadOrders();
  } catch (err) { toast(err.message, 'error'); }
}
window.shipOrder = shipOrder;

/* ---------- New order modal ---------- */
$('#new-order-btn').addEventListener('click', openNewOrderModal);

async function openNewOrderModal() {
  const customers = await api('/api/customers?size=100');
  const products = await api('/api/products?size=100');
  state.customers = customers.content;
  state.products = products.content;
  const customerOptions = state.customers.map((c) => `<option value="${c.id}">${esc(c.name)} - ${esc(c.city)}</option>`).join('');
  const productOptions = state.products.map((p) => `<option value="${p.id}" data-price="${p.price}" data-stock="${p.stock}">${esc(p.sku)} - ${esc(p.name)} (stock ${p.stock})</option>`).join('');
  const body = `
    <div class="form-grid">
      <div class="form-field"><label>Customer</label>
        <select id="order-customer">${customerOptions}</select></div>
      <div class="form-field"><label>Payment method</label>
        <select id="order-payment">
          <option value="COD">Cash on delivery</option>
          <option value="UPI">UPI</option>
          <option value="CARD">Card</option>
          <option value="NETBANKING">Net banking</option>
        </select></div>
      <div class="form-field full"><label>Notes</label><input id="order-notes" /></div>
    </div>
    <h4 style="margin:14px 0 8px;">Items</h4>
    <div id="order-items"></div>
    <button class="btn btn-ghost" onclick="addOrderItemRow()" style="margin-top:8px;">+ Add item</button>
    <div style="margin-top:12px; font-weight:700;">Total: <span id="order-total">Rs.0.00</span></div>
    <div class="modal-actions">
      <button class="btn btn-ghost" onclick="closeModal()">Cancel</button>
      <button class="btn btn-primary" onclick="submitOrder()">Create order</button>
    </div>
  `;
  openModal('New order', body);
  addOrderItemRow();
  updateOrderTotal();
}
window.openNewOrderModal = openNewOrderModal;

function addOrderItemRow() {
  const container = $('#order-items');
  const products = state.products;
  const productOptions = products.map((p) => `<option value="${p.id}" data-price="${p.price}" data-stock="${p.stock}">${esc(p.sku)} - ${esc(p.name)}</option>`).join('');
  const row = document.createElement('div');
  row.className = 'form-grid';
  row.style.marginBottom = '8px';
  row.innerHTML = `
    <div class="form-field"><label>Product</label>
      <select class="order-item-product">${productOptions}</select></div>
    <div class="form-field"><label>Quantity</label>
      <input type="number" class="order-item-qty" value="1" min="1" /></div>
  `;
  container.appendChild(row);
  row.querySelector('.order-item-product').addEventListener('change', updateOrderTotal);
  row.querySelector('.order-item-qty').addEventListener('input', updateOrderTotal);
}
window.addOrderItemRow = addOrderItemRow;

function updateOrderTotal() {
  let total = 0;
  $$('.order-item-product').forEach((sel, idx) => {
    const qtyInputs = $$('.order-item-qty');
    const qty = Number(qtyInputs[idx].value) || 0;
    const opt = sel.selectedOptions[0];
    const price = Number(opt ? opt.dataset.price : 0);
    total += price * qty;
  });
  const shipping = total >= 499 ? 0 : 49;
  $('#order-total').textContent = money(total + shipping);
}
window.updateOrderTotal = updateOrderTotal;

async function submitOrder() {
  const customerId = Number($('#order-customer').value);
  const paymentMethod = $('#order-payment').value;
  const notes = $('#order-notes').value.trim();
  const items = [];
  $$('.order-item-product').forEach((sel, idx) => {
    const qtyInputs = $$('.order-item-qty');
    items.push({ productId: Number(sel.value), quantity: Number(qtyInputs[idx].value) });
  });
  try {
    await api('/api/orders', {
      method: 'POST',
      body: JSON.stringify({ customerId, paymentMethod, items, notes: notes || null }),
    });
    toast('Order created', 'success');
    closeModal();
    loadOrders();
    loadDashboard();
  } catch (err) { toast(err.message, 'error'); }
}
window.submitOrder = submitOrder;

/* ---------- Returns ---------- */
let returnsState = { status: '' };

async function loadReturns() {
  const params = new URLSearchParams();
  params.set('size', '50');
  if (returnsState.status) params.set('status', returnsState.status);
  const data = await api('/api/returns?' + params.toString());
  const tbody = $('#returns-tbody');
  if (!data.content.length) {
    tbody.innerHTML = '<tr><td colspan="7" class="empty">No return requests.</td></tr>';
  } else {
    tbody.innerHTML = data.content.map((r) => `
      <tr>
        <td>${esc(r.returnNumber)}</td>
        <td><a class="link-btn" onclick="viewOrder(${r.orderId})">${esc(r.orderNumber)}</a></td>
        <td>${esc(r.customerName)}</td>
        <td>${esc(r.reason)}</td>
        <td>${money(r.refundAmount)}</td>
        <td><span class="pill pill-${r.status}">${r.status}</span></td>
        <td>${new Date(r.createdAt).toLocaleDateString()}</td>
      </tr>
    `).join('') + actionColumn(data.content);
  }
}
function actionColumn(returns) {
  // attach action buttons by re-rendering last column via separate approach: instead add buttons in status cell
  return '';
}
// Re-render returns with action buttons inline:
async function loadReturns2() {
  const params = new URLSearchParams();
  params.set('size', '50');
  if (returnsState.status) params.set('status', returnsState.status);
  const data = await api('/api/returns?' + params.toString());
  const tbody = $('#returns-tbody');
  if (!data.content.length) {
    tbody.innerHTML = '<tr><td colspan="8" class="empty">No return requests.</td></tr>';
    return;
  }
  tbody.innerHTML = data.content.map((r) => {
    let actions = '';
    if (r.status === 'REQUESTED') {
      actions = `<button class="btn btn-success" onclick="updateReturnStatus(${r.id}, 'APPROVED')">Approve</button>
                 <button class="btn btn-danger" onclick="updateReturnStatus(${r.id}, 'REJECTED')">Reject</button>`;
    } else if (r.status === 'APPROVED') {
      actions = `<button class="btn btn-warning" onclick="updateReturnStatus(${r.id}, 'RECEIVED')">Mark received</button>`;
    } else if (r.status === 'RECEIVED') {
      actions = `<button class="btn btn-primary" onclick="updateReturnStatus(${r.id}, 'REFUNDED')">Refund</button>`;
    }
    return `<tr>
      <td>${esc(r.returnNumber)}</td>
      <td><a class="link-btn" onclick="viewOrder(${r.orderId})">${esc(r.orderNumber)}</a></td>
      <td>${esc(r.customerName)}</td>
      <td>${esc(r.reason)}</td>
      <td>${money(r.refundAmount)}</td>
      <td><span class="pill pill-${r.status}">${r.status}</span></td>
      <td>${new Date(r.createdAt).toLocaleDateString()}</td>
      <td class="actions">${actions}</td>
    </tr>`;
  }).join('');
}
// override loadReturns with the richer version
loadReturns = loadReturns2;

$('#return-status-filter').addEventListener('change', (e) => { returnsState.status = e.target.value; loadReturns(); });

async function updateReturnStatus(id, status) {
  try {
    await api('/api/returns/' + id + '/status', {
      method: 'PATCH',
      body: JSON.stringify({ status }),
    });
    toast('Return updated to ' + status, 'success');
    loadReturns();
    loadDashboard();
  } catch (err) { toast(err.message, 'error'); }
}
window.updateReturnStatus = updateReturnStatus;

$('#new-return-btn').addEventListener('click', openNewReturnModal);

async function openNewReturnModal() {
  const orders = await api('/api/orders?status=DELIVERED&size=50');
  const options = orders.content.map((o) => `<option value="${o.id}">${esc(o.orderNumber)} - ${esc(o.customerName)} (${money(o.totalAmount)})</option>`).join('');
  const body = `
    <div class="form-grid">
      <div class="form-field full"><label>Delivered order</label><select id="return-order">${options}</select></div>
      <div class="form-field full"><label>Reason</label><textarea id="return-reason"></textarea></div>
    </div>
    <div class="modal-actions">
      <button class="btn btn-ghost" onclick="closeModal()">Cancel</button>
      <button class="btn btn-primary" onclick="submitReturn()">Create return</button>
    </div>
  `;
  openModal('New return request', body);
}
window.openNewReturnModal = openNewReturnModal;

async function submitReturn() {
  try {
    await api('/api/returns', {
      method: 'POST',
      body: JSON.stringify({ orderId: Number($('#return-order').value), reason: $('#return-reason').value.trim() }),
    });
    toast('Return request created', 'success');
    closeModal();
    loadReturns();
  } catch (err) { toast(err.message, 'error'); }
}
window.submitReturn = submitReturn;

function openReturnForOrder(orderId) {
  closeModal();
  openNewReturnModal().then(() => {
    const sel = $('#return-order');
    if (sel) sel.value = orderId;
  });
}
window.openReturnForOrder = openReturnForOrder;

/* ---------- Products ---------- */
let productsState = { q: '', category: '', lowStock: false };

async function loadProducts() {
  const params = new URLSearchParams();
  params.set('size', '100');
  if (productsState.q) params.set('q', productsState.q);
  if (productsState.category) params.set('category', productsState.category);
  if (productsState.lowStock) params.set('lowStock', 'true');
  const data = await api('/api/products?' + params.toString());
  state.products = data.content;
  // categories
  const cats = Array.from(new Set(data.content.map((p) => p.category))).sort();
  const catSelect = $('#product-category-filter');
  const current = catSelect.value;
  catSelect.innerHTML = '<option value="">All categories</option>' + cats.map((c) => `<option ${c === current ? 'selected' : ''}>${esc(c)}</option>`).join('');
  const tbody = $('#products-tbody');
  if (!data.content.length) {
    tbody.innerHTML = '<tr><td colspan="7" class="empty">No products.</td></tr>';
  } else {
    tbody.innerHTML = data.content.map((p) => `
      <tr>
        <td>${esc(p.sku)}</td>
        <td>${esc(p.name)}</td>
        <td>${esc(p.category)}</td>
        <td>${money(p.price)}</td>
        <td class="${p.lowStock ? 'low-stock' : ''}">${p.stock}</td>
        <td>${p.active ? '<span class="pill pill-PAID">ACTIVE</span>' : '<span class="pill pill-CANCELLED">INACTIVE</span>'}</td>
        <td class="actions">
          <button class="btn btn-ghost" onclick="editProduct(${p.id})">Edit</button>
          <button class="btn btn-ghost" onclick="adjustStock(${p.id})">Stock</button>
          ${p.active ? `<button class="btn btn-danger" onclick="deactivateProduct(${p.id})">Deactivate</button>` : ''}
        </td>
      </tr>
    `).join('');
  }
}

$('#product-search').addEventListener('input', (e) => { productsState.q = e.target.value; loadProducts(); });
$('#product-category-filter').addEventListener('change', (e) => { productsState.category = e.target.value; loadProducts(); });
$('#low-stock-only').addEventListener('change', (e) => { productsState.lowStock = e.target.checked; loadProducts(); });

$('#new-product-btn').addEventListener('click', () => openProductModal());

async function openProductModal(product = null) {
  const body = `
    <div class="form-grid">
      <div class="form-field"><label>SKU</label><input id="prod-sku" value="${esc(product ? product.sku : '')}" /></div>
      <div class="form-field"><label>Name</label><input id="prod-name" value="${esc(product ? product.name : '')}" /></div>
      <div class="form-field"><label>Category</label><input id="prod-category" value="${esc(product ? product.category : '')}" /></div>
      <div class="form-field"><label>Price</label><input type="number" step="0.01" id="prod-price" value="${product ? product.price : ''}" /></div>
      <div class="form-field"><label>Stock</label><input type="number" id="prod-stock" value="${product ? product.stock : 0}" /></div>
      <div class="form-field"><label>Low stock threshold</label><input type="number" id="prod-threshold" value="${product ? product.lowStockThreshold : 5}" /></div>
      <div class="form-field"><label>Active</label>
        <select id="prod-active"><option value="true" ${!product || product.active ? 'selected' : ''}>Active</option><option value="false" ${product && !product.active ? 'selected' : ''}>Inactive</option></select></div>
    </div>
    <div class="modal-actions">
      <button class="btn btn-ghost" onclick="closeModal()">Cancel</button>
      <button class="btn btn-primary" onclick="submitProduct(${product ? product.id : 'null'})">Save</button>
    </div>
  `;
  openModal(product ? 'Edit product' : 'New product', body);
}
window.openProductModal = openProductModal;

async function editProduct(id) {
  const product = state.products.find((p) => p.id === id) || await api('/api/products/' + id);
  openProductModal(product);
}
window.editProduct = editProduct;

async function submitProduct(id) {
  const payload = {
    sku: $('#prod-sku').value.trim(),
    name: $('#prod-name').value.trim(),
    category: $('#prod-category').value.trim(),
    price: Number($('#prod-price').value),
    stock: Number($('#prod-stock').value),
    lowStockThreshold: Number($('#prod-threshold').value),
    active: $('#prod-active').value === 'true',
  };
  try {
    if (id) {
      await api('/api/products/' + id, { method: 'PUT', body: JSON.stringify(payload) });
      toast('Product updated', 'success');
    } else {
      await api('/api/products', { method: 'POST', body: JSON.stringify(payload) });
      toast('Product created', 'success');
    }
    closeModal();
    loadProducts();
  } catch (err) { toast(err.message, 'error'); }
}
window.submitProduct = submitProduct;

async function adjustStock(id) {
  const delta = prompt('Stock change (use negative to reduce)');
  if (delta === null || delta.trim() === '') return;
  const reason = prompt('Reason (optional)') || '';
  try {
    await api('/api/products/' + id + '/stock', {
      method: 'PATCH',
      body: JSON.stringify({ delta: Number(delta), reason }),
    });
    toast('Stock adjusted', 'success');
    loadProducts();
  } catch (err) { toast(err.message, 'error'); }
}
window.adjustStock = adjustStock;

async function deactivateProduct(id) {
  if (!confirm('Deactivate this product?')) return;
  try {
    await api('/api/products/' + id, { method: 'DELETE' });
    toast('Product deactivated', 'success');
    loadProducts();
  } catch (err) { toast(err.message, 'error'); }
}
window.deactivateProduct = deactivateProduct;

/* ---------- Customers ---------- */
let customersState = { q: '' };

async function loadCustomers() {
  const params = new URLSearchParams();
  params.set('size', '100');
  if (customersState.q) params.set('q', customersState.q);
  const data = await api('/api/customers?' + params.toString());
  state.customers = data.content;
  const tbody = $('#customers-tbody');
  if (!data.content.length) {
    tbody.innerHTML = '<tr><td colspan="5" class="empty">No customers.</td></tr>';
  } else {
    tbody.innerHTML = data.content.map((c) => `
      <tr>
        <td>${esc(c.name)}</td>
        <td>${esc(c.phone)}</td>
        <td>${esc(c.email)}</td>
        <td>${esc(c.city)}</td>
        <td class="actions"><button class="btn btn-ghost" onclick="editCustomer(${c.id})">Edit</button></td>
      </tr>
    `).join('');
  }
}

$('#customer-search').addEventListener('input', (e) => { customersState.q = e.target.value; loadCustomers(); });

$('#new-customer-btn').addEventListener('click', () => openCustomerModal());

async function openCustomerModal(customer = null) {
  const body = `
    <div class="form-grid">
      <div class="form-field"><label>Name</label><input id="cust-name" value="${esc(customer ? customer.name : '')}" /></div>
      <div class="form-field"><label>Phone</label><input id="cust-phone" value="${esc(customer ? customer.phone : '')}" /></div>
      <div class="form-field"><label>Email</label><input id="cust-email" value="${esc(customer ? customer.email : '')}" /></div>
      <div class="form-field"><label>City</label><input id="cust-city" value="${esc(customer ? customer.city : '')}" /></div>
      <div class="form-field full"><label>Address</label><input id="cust-address" value="${esc(customer ? (customer.address || '') : '')}" /></div>
    </div>
    <div class="modal-actions">
      <button class="btn btn-ghost" onclick="closeModal()">Cancel</button>
      <button class="btn btn-primary" onclick="submitCustomer(${customer ? customer.id : 'null'})">Save</button>
    </div>
  `;
  openModal(customer ? 'Edit customer' : 'New customer', body);
}
window.openCustomerModal = openCustomerModal;

async function editCustomer(id) {
  const customer = state.customers.find((c) => c.id === id) || await api('/api/customers/' + id);
  openCustomerModal(customer);
}
window.editCustomer = editCustomer;

async function submitCustomer(id) {
  const payload = {
    name: $('#cust-name').value.trim(),
    phone: $('#cust-phone').value.trim(),
    email: $('#cust-email').value.trim(),
    city: $('#cust-city').value.trim(),
    address: $('#cust-address').value.trim() || null,
  };
  try {
    if (id) {
      await api('/api/customers/' + id, { method: 'PUT', body: JSON.stringify(payload) });
      toast('Customer updated', 'success');
    } else {
      await api('/api/customers', { method: 'POST', body: JSON.stringify(payload) });
      toast('Customer created', 'success');
    }
    closeModal();
    loadCustomers();
  } catch (err) { toast(err.message, 'error'); }
}
window.submitCustomer = submitCustomer;

/* ---------- Tickets ---------- */
let ticketsState = { status: '', priority: '', q: '' };

async function loadTickets() {
  const params = new URLSearchParams();
  params.set('size', '50');
  if (ticketsState.status) params.set('status', ticketsState.status);
  if (ticketsState.priority) params.set('priority', ticketsState.priority);
  if (ticketsState.q) params.set('q', ticketsState.q);
  const data = await api('/api/tickets?' + params.toString());
  const tbody = $('#tickets-tbody');
  if (!data.content.length) {
    tbody.innerHTML = '<tr><td colspan="7" class="empty">No tickets.</td></tr>';
  } else {
    tbody.innerHTML = data.content.map((t) => `
      <tr>
        <td><a class="link-btn" onclick="viewTicket(${t.id})">${esc(t.ticketNumber)}</a></td>
        <td>${esc(t.subject)}</td>
        <td>${esc(t.customerName)}</td>
        <td><span class="pill pill-${t.priority}">${t.priority}</span></td>
        <td><span class="pill pill-${t.status}">${t.status}</span></td>
        <td>${esc(t.assignedToName || '-')}</td>
        <td>${t.messageCount}</td>
      </tr>
    `).join('');
  }
}

$('#ticket-search').addEventListener('input', (e) => { ticketsState.q = e.target.value; loadTickets(); });
$('#ticket-status-filter').addEventListener('change', (e) => { ticketsState.status = e.target.value; loadTickets(); });
$('#ticket-priority-filter').addEventListener('change', (e) => { ticketsState.priority = e.target.value; loadTickets(); });

async function viewTicket(id) {
  const ticket = await api('/api/tickets/' + id);
  const messages = ticket.messages.map((m) => `
    <div style="padding:8px 0; border-bottom:1px solid var(--border);">
      <div class="muted">${esc(m.authorName)} (${esc(m.authorRole)}) &middot; ${new Date(m.createdAt).toLocaleString()}</div>
      <div>${esc(m.body)}</div>
    </div>
  `).join('');
  const statusOptions = ['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED']
    .map((s) => `<option value="${s}" ${s === ticket.status ? 'selected' : ''}>${s}</option>`).join('');
  const userOptions = state.users ? state.users.map((u) => `<option value="${u.id}" ${u.id === ticket.assignedToId ? 'selected' : ''}>${esc(u.name)}</option>`).join('') : '';
  const body = `
    <h4>${esc(ticket.ticketNumber)} &middot; ${esc(ticket.subject)}</h4>
    <p><strong>Customer:</strong> ${esc(ticket.customerName)} (${esc(ticket.customerPhone)})</p>
    ${ticket.orderNumber ? `<p><strong>Order:</strong> ${esc(ticket.orderNumber)}</p>` : ''}
    <p><strong>Description:</strong> ${esc(ticket.description)}</p>
    <div class="form-grid" style="margin-top:10px;">
      <div class="form-field"><label>Status</label><select id="ticket-status">${statusOptions}</select></div>
      <div class="form-field"><label>Priority</label>
        <select id="ticket-priority">
          <option value="LOW" ${ticket.priority === 'LOW' ? 'selected' : ''}>LOW</option>
          <option value="MEDIUM" ${ticket.priority === 'MEDIUM' ? 'selected' : ''}>MEDIUM</option>
          <option value="HIGH" ${ticket.priority === 'HIGH' ? 'selected' : ''}>HIGH</option>
        </select></div>
      <div class="form-field full"><label>Assign to</label><select id="ticket-assignee"><option value="">Unassigned</option>${userOptions}</select></div>
    </div>
    <h4 style="margin:14px 0 6px;">Conversation</h4>
    <div>${messages || '<div class="empty">No replies yet.</div>'}</div>
    <div class="form-field full" style="margin-top:10px;">
      <label>Reply</label><textarea id="ticket-reply"></textarea>
    </div>
    <div class="modal-actions">
      <button class="btn btn-ghost" onclick="closeModal()">Close</button>
      <button class="btn btn-warning" onclick="updateTicket(${ticket.id})">Update</button>
      <button class="btn btn-primary" onclick="replyTicket(${ticket.id})">Reply</button>
    </div>
  `;
  openModal('Ticket details', body);
  loadUsersForTickets();
}
window.viewTicket = viewTicket;

async function loadUsersForTickets() {
  try {
    const users = await api('/api/users');
    state.users = users;
    const sel = $('#ticket-assignee');
    if (sel && sel.options.length <= 1) {
      users.forEach((u) => {
        const opt = document.createElement('option');
        opt.value = u.id; opt.textContent = u.name + ' (' + u.role + ')';
        sel.appendChild(opt);
      });
    }
  } catch (e) { /* ignore for non-admin */ }
}

async function updateTicket(id) {
  const status = $('#ticket-status').value;
  const priority = $('#ticket-priority').value;
  const assignedToId = $('#ticket-assignee').value ? Number($('#ticket-assignee').value) : null;
  try {
    await api('/api/tickets/' + id, {
      method: 'PATCH',
      body: JSON.stringify({ status, priority, assignedToId }),
    });
    toast('Ticket updated', 'success');
    closeModal();
    loadTickets();
  } catch (err) { toast(err.message, 'error'); }
}
window.updateTicket = updateTicket;

async function replyTicket(id) {
  const message = $('#ticket-reply').value.trim();
  if (!message) { toast('Reply cannot be empty', 'error'); return; }
  try {
    await api('/api/tickets/' + id + '/messages', {
      method: 'POST',
      body: JSON.stringify({ message }),
    });
    toast('Reply sent', 'success');
    viewTicket(id);
    loadTickets();
  } catch (err) { toast(err.message, 'error'); }
}
window.replyTicket = replyTicket;

$('#new-ticket-btn').addEventListener('click', openNewTicketModal);

async function openNewTicketModal() {
  const customers = await api('/api/customers?size=100');
  const orders = await api('/api/orders?size=100');
  const customerOptions = customers.content.map((c) => `<option value="${c.id}">${esc(c.name)} - ${esc(c.city)}</option>`).join('');
  const orderOptions = '<option value="">No order</option>' + orders.content.map((o) => `<option value="${o.id}">${esc(o.orderNumber)}</option>`).join('');
  const body = `
    <div class="form-grid">
      <div class="form-field"><label>Customer</label><select id="ticket-customer">${customerOptions}</select></div>
      <div class="form-field"><label>Related order</label><select id="ticket-order">${orderOptions}</select></div>
      <div class="form-field"><label>Priority</label>
        <select id="ticket-priority-new"><option>MEDIUM</option><option>LOW</option><option>HIGH</option></select></div>
      <div class="form-field full"><label>Subject</label><input id="ticket-subject" /></div>
      <div class="form-field full"><label>Description</label><textarea id="ticket-description"></textarea></div>
    </div>
    <div class="modal-actions">
      <button class="btn btn-ghost" onclick="closeModal()">Cancel</button>
      <button class="btn btn-primary" onclick="submitTicket()">Create ticket</button>
    </div>
  `;
  openModal('New support ticket', body);
}
window.openNewTicketModal = openNewTicketModal;

async function submitTicket() {
  const customerId = Number($('#ticket-customer').value);
  const orderIdRaw = $('#ticket-order').value;
  const orderId = orderIdRaw ? Number(orderIdRaw) : null;
  const payload = {
    customerId,
    orderId,
    subject: $('#ticket-subject').value.trim(),
    description: $('#ticket-description').value.trim(),
    priority: $('#ticket-priority-new').value,
  };
  try {
    await api('/api/tickets', { method: 'POST', body: JSON.stringify(payload) });
    toast('Ticket created', 'success');
    closeModal();
    loadTickets();
  } catch (err) { toast(err.message, 'error'); }
}
window.submitTicket = submitTicket;

/* ---------- Audit ---------- */
async function loadAudit() {
  const data = await api('/api/audit?size=100');
  const tbody = $('#audit-tbody');
  if (!data.content.length) {
    tbody.innerHTML = '<tr><td colspan="5" class="empty">No audit entries.</td></tr>';
  } else {
    tbody.innerHTML = data.content.map((a) => `
      <tr>
        <td>${new Date(a.createdAt).toLocaleString()}</td>
        <td>${esc(a.actorName)}</td>
        <td><span class="pill pill-PACKED">${esc(a.action)}</span></td>
        <td>${esc(a.entityType)}${a.entityId ? ' #' + esc(a.entityId) : ''}</td>
        <td>${esc(a.details || '')}</td>
      </tr>
    `).join('');
  }
}

/* ---------- Modal helpers ---------- */
function openModal(title, body) {
  const root = $('#modal-root');
  root.classList.remove('hidden');
  root.innerHTML = `<div class="modal"><h3>${esc(title)}</h3>${body}</div>`;
  root.onclick = (e) => { if (e.target === root) closeModal(); };
}
function closeModal() {
  const root = $('#modal-root');
  root.classList.add('hidden');
  root.innerHTML = '';
}
window.closeModal = closeModal;

/* ---------- Bootstrap ---------- */
async function bootstrap() {
  if (!state.token) { showLogin(); return; }
  try {
    const me = await api('/api/auth/me');
    state.user = me;
    showApp();
  } catch (e) {
    logout();
  }
}

bootstrap();

/* Reconciliation module */
async function loadRecon() {
  try {
    const batches = await api('/api/reconciliation/batches');
    const tbody = document.getElementById('recon-batches');
    tbody.innerHTML = batches.map((b) => `
      <tr><td>${b.id}</td><td>${b.type}</td><td>${esc(b.fileName)}</td><td>${b.acceptedCount}</td><td>${b.rejectedCount}</td><td>${b.duplicateCount}</td></tr>
    `).join('') || '<tr><td colspan="6" class="empty">No batches.</td></tr>';
    await loadReconRecords();
  } catch (err) { toast(err.message, 'error'); }
}

async function previewRecon() {
  const type = document.getElementById('recon-type').value;
  const csv = document.getElementById('recon-csv').value;
  try {
    const rows = await api('/api/reconciliation/preview', { method: 'POST', body: JSON.stringify({ type, csv }) });
    const root = document.getElementById('recon-preview');
    root.innerHTML = '<table class="data-table"><thead><tr><th>Row</th><th>Valid</th><th>Errors</th></tr></thead><tbody>' +
      rows.map((r) => `<tr><td>${r.rowNumber}</td><td>${r.valid}</td><td>${(r.errors||[]).join(', ')}</td></tr>`).join('') +
      '</tbody></table>';
  } catch (err) { toast(err.message, 'error'); }
}

async function commitRecon() {
  const type = document.getElementById('recon-type').value;
  const fileName = document.getElementById('recon-file').value || 'statement.csv';
  const csv = document.getElementById('recon-csv').value;
  try {
    const batch = await api('/api/reconciliation/import', { method: 'POST', body: JSON.stringify({ type, fileName, csv }) });
    toast('Imported: accepted ' + batch.acceptedCount + ', rejected ' + batch.rejectedCount + ', duplicates ' + batch.duplicateCount, 'success');
    document.getElementById('recon-preview').innerHTML = '';
    loadRecon();
  } catch (err) { toast(err.message, 'error'); }
}

async function loadReconRecords() {
  const type = document.getElementById('recon-record-type').value;
  const status = document.getElementById('recon-record-status').value;
  const params = new URLSearchParams();
  if (type) params.set('type', type);
  if (status) params.set('status', status);
  try {
    const recs = await api('/api/reconciliation/records?' + params.toString());
    const tbody = document.getElementById('recon-records');
    tbody.innerHTML = recs.map((r) => `
      <tr>
        <td>${esc(r.reference)}</td><td>${r.recordType}</td><td>${r.expectedAmount}</td><td>${r.actualAmount}</td><td>${r.variance}</td><td>${r.status}</td>
        <td class="actions">
          ${r.status !== 'RESOLVED' ? `<button class="btn btn-success" onclick="resolveRecon(${r.id})">Resolve</button>` : `<button class="btn btn-ghost" onclick="reopenRecon(${r.id})">Reopen</button>`}
        </td>
      </tr>
    `).join('') || '<tr><td colspan="7" class="empty">No records.</td></tr>';
  } catch (err) { toast(err.message, 'error'); }
}

async function resolveRecon(id) {
  const reason = prompt('Resolution reason');
  if (!reason) return;
  try {
    await api('/api/reconciliation/records/' + id + '/resolve', { method: 'POST', body: JSON.stringify({ reason }) });
    toast('Resolved', 'success');
    loadReconRecords();
  } catch (err) { toast(err.message, 'error'); }
}

async function reopenRecon(id) {
  const reason = prompt('Reopen reason');
  if (!reason) return;
  try {
    await api('/api/reconciliation/records/' + id + '/reopen', { method: 'POST', body: JSON.stringify({ reason }) });
    toast('Reopened', 'success');
    loadReconRecords();
  } catch (err) { toast(err.message, 'error'); }
}

function exportRecon() {
  const type = document.getElementById('recon-record-type').value;
  const url = '/api/reconciliation/export' + (type ? '?type=' + encodeURIComponent(type) : '');
  window.open(url, '_blank');
}

window.previewRecon = previewRecon;
window.commitRecon = commitRecon;
window.loadReconRecords = loadReconRecords;
window.resolveRecon = resolveRecon;
window.reopenRecon = reopenRecon;
window.exportRecon = exportRecon;
