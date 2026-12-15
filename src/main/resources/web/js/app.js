const elements = {
  rows: document.querySelector('#application-rows'),
  table: document.querySelector('#table-frame'),
  filters: document.querySelector('#application-filters'),
  search: document.querySelector('#application-search'),
  statusFilter: document.querySelector('#status-filter'),
  dateSort: document.querySelector('#date-sort'),
  clearFilters: document.querySelector('#clear-filters'),
  clearEmptyFilters: document.querySelector('#clear-empty-filters'),
  loading: document.querySelector('#loading-state'),
  empty: document.querySelector('#empty-state'),
  noResults: document.querySelector('#no-results-state'),
  error: document.querySelector('#error-state'),
  errorMessage: document.querySelector('#error-message'),
  count: document.querySelector('#record-count'),
  total: document.querySelector('#stat-total'),
  active: document.querySelector('#stat-active'),
  selected: document.querySelector('#stat-selected'),
  connection: document.querySelector('#connection-label'),
  connectionIndicator: document.querySelector('.connection-indicator'),
  retry: document.querySelector('#retry-button'),
  dialog: document.querySelector('#application-dialog'),
  dialogEyebrow: document.querySelector('#dialog-eyebrow'),
  dialogTitle: document.querySelector('#dialog-title'),
  form: document.querySelector('#application-form'),
  closeDialog: document.querySelector('#dialog-close'),
  cancelDialog: document.querySelector('#dialog-cancel'),
  saveButton: document.querySelector('#save-application'),
  saveLabel: document.querySelector('.save-label'),
  formError: document.querySelector('#form-error'),
  toast: document.querySelector('#success-toast'),
  toastMessage: document.querySelector('#toast-message'),
  deleteDialog: document.querySelector('#delete-dialog'),
  deleteCompany: document.querySelector('#delete-company'),
  deleteRole: document.querySelector('#delete-role'),
  deleteError: document.querySelector('#delete-error'),
  cancelDelete: document.querySelector('#delete-cancel'),
  confirmDelete: document.querySelector('#confirm-delete')
};

const formFields = {
  company: { input: document.querySelector('#company'), error: document.querySelector('#company-error') },
  role: { input: document.querySelector('#role'), error: document.querySelector('#role-error') },
  applicationDate: { input: document.querySelector('#application-date'), error: document.querySelector('#application-date-error') },
  status: { input: document.querySelector('#status'), error: document.querySelector('#status-error') },
  jobUrl: { input: document.querySelector('#job-url'), error: document.querySelector('#job-url-error') }
};

const acceptedStatuses = new Set(['Applied', 'OA', 'Interview', 'Selected', 'Rejected']);
const statusClasses = {
  Applied: 'status-applied',
  OA: 'status-oa',
  Interview: 'status-interview',
  Selected: 'status-selected',
  Rejected: 'status-rejected'
};
let activeDialogTrigger = null;
let isSaving = false;
let editingApplicationId = null;
let activeDeleteTrigger = null;
let pendingDeleteApplication = null;
let isDeleting = false;
let deleteTargetMissing = false;
let toastTimeout = null;
let applications = [];

function formatDate(value) {
  if (!value) return '—';

  const date = new Date(`${value}T00:00:00`);
  if (Number.isNaN(date.getTime())) return value;

  return new Intl.DateTimeFormat(undefined, {
    day: 'numeric',
    month: 'short',
    year: 'numeric'
  }).format(date);
}

function companyInitials(company) {
  return String(company || '?')
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((word) => word.charAt(0))
    .join('')
    .toUpperCase() || '?';
}

function createActionIcon(action) {
  const namespace = 'http://www.w3.org/2000/svg';
  const icon = document.createElementNS(namespace, 'svg');
  const path = document.createElementNS(namespace, 'path');
  icon.setAttribute('viewBox', '0 0 20 20');
  icon.setAttribute('fill', 'none');
  icon.setAttribute('aria-hidden', 'true');
  path.setAttribute('d', action === 'edit'
    ? 'm4 14.8 10.5-10.5 1.6 1.6L5.6 16H4v-1.2ZM12.9 5.9l1.6 1.6'
    : 'M4.5 6h11M8 6V4.5h4V6m-6.5 0 1 10h7l1-10M8.5 9v4.5M11.5 9v4.5');
  path.setAttribute('stroke', 'currentColor');
  path.setAttribute('stroke-width', '1.4');
  path.setAttribute('stroke-linecap', 'round');
  path.setAttribute('stroke-linejoin', 'round');
  icon.append(path);
  return icon;
}

function createApplicationRow(application) {
  const row = document.createElement('tr');
  const companyCell = document.createElement('td');
  const company = document.createElement('div');
  const mark = document.createElement('span');
  const companyName = document.createElement('span');
  const roleCell = document.createElement('td');
  const dateCell = document.createElement('td');
  const statusCell = document.createElement('td');
  const badge = document.createElement('span');
  const actionCell = document.createElement('td');
  const editButton = document.createElement('button');
  const deleteButton = document.createElement('button');

  company.className = 'company-cell';
  mark.className = 'company-mark';
  mark.setAttribute('aria-hidden', 'true');
  mark.textContent = companyInitials(application.company);
  companyName.textContent = application.company || 'Untitled company';
  company.append(mark, companyName);
  companyCell.append(company);

  roleCell.className = 'role-cell';
  roleCell.textContent = application.role || '—';
  dateCell.className = 'date-cell';
  dateCell.textContent = formatDate(application.applicationDate);

  badge.className = `status-badge ${statusClasses[application.status] || 'status-applied'}`;
  badge.textContent = application.status || 'Unknown';
  statusCell.append(badge);

  actionCell.className = 'action-cell';
  editButton.className = 'table-edit-button';
  editButton.type = 'button';
  editButton.append(createActionIcon('edit'), document.createTextNode('Edit'));
  editButton.dataset.applicationId = String(application.id);
  editButton.setAttribute('aria-label', `Edit ${application.company || 'application'}`);
  editButton.addEventListener('click', (event) => openApplicationDialogForEdit(application, event.currentTarget));
  deleteButton.className = 'table-delete-button';
  deleteButton.type = 'button';
  deleteButton.append(createActionIcon('delete'), document.createTextNode('Delete'));
  deleteButton.dataset.applicationId = String(application.id);
  deleteButton.setAttribute('aria-label', `Delete ${application.company || 'application'}`);
  deleteButton.addEventListener('click', (event) => openDeleteConfirmation(application, event.currentTarget));
  actionCell.append(editButton, deleteButton);

  row.append(companyCell, roleCell, dateCell, statusCell, actionCell);

  return row;
}

function updateStatistics(applications) {
  const activeStatuses = new Set(['Applied', 'OA', 'Interview']);
  elements.total.textContent = applications.length.toLocaleString();
  elements.active.textContent = applications
    .filter((application) => activeStatuses.has(application.status)).length.toLocaleString();
  elements.selected.textContent = applications
    .filter((application) => application.status === 'Selected').length.toLocaleString();
}

function setConnectionState(state) {
  elements.connectionIndicator.classList.toggle('is-connected', state === 'connected');
  elements.connectionIndicator.classList.toggle('is-error', state === 'error');
  elements.connection.textContent = state === 'connected'
    ? 'Tracker connected'
    : state === 'error'
      ? 'Tracker unavailable'
      : 'Connecting to your tracker';
}

function showState(state) {
  elements.loading.hidden = state !== 'loading';
  elements.empty.hidden = state !== 'empty';
  elements.noResults.hidden = state !== 'no-results';
  elements.error.hidden = state !== 'error';
  elements.table.hidden = state !== 'table';
  elements.filters.hidden = state !== 'table' && state !== 'no-results';
}

function renderApplications() {
  const search = elements.search.value.trim().toLocaleLowerCase();
  const status = elements.statusFilter.value;
  const direction = elements.dateSort.value;
  const visibleApplications = applications
    .map((application, index) => ({ application, index }))
    .filter(({ application }) => {
      const matchesSearch = !search || `${application.company || ''} ${application.role || ''}`
        .toLocaleLowerCase().includes(search);
      const matchesStatus = status === 'all' || application.status === status;
      return matchesSearch && matchesStatus;
    })
    .sort((left, right) => {
      const comparison = String(left.application.applicationDate || '')
        .localeCompare(String(right.application.applicationDate || ''));
      const byDate = direction === 'newest' ? -comparison : comparison;
      return byDate || left.index - right.index;
    })
    .map(({ application }) => application);

  elements.rows.replaceChildren(...visibleApplications.map(createApplicationRow));
  elements.count.textContent = `Showing ${visibleApplications.length} of ${applications.length} ${applications.length === 1 ? 'application' : 'applications'}`;
  showState(visibleApplications.length === 0 ? 'no-results' : 'table');
}

function clearFilters() {
  elements.search.value = '';
  elements.statusFilter.value = 'all';
  elements.dateSort.value = 'newest';
  renderApplications();
}

elements.search.addEventListener('input', renderApplications);
elements.statusFilter.addEventListener('change', renderApplications);
elements.dateSort.addEventListener('change', renderApplications);
elements.clearFilters.addEventListener('click', clearFilters);
elements.clearEmptyFilters.addEventListener('click', clearFilters);

async function loadApplications() {
  showState('loading');
  elements.count.textContent = 'Loading records';
  setConnectionState('loading');

  try {
    const response = await fetch('/api/applications', {
      headers: { Accept: 'application/json' }
    });

    if (!response.ok) {
      throw new Error(`Request failed with status ${response.status}`);
    }

    const loadedApplications = await response.json();
    if (!Array.isArray(loadedApplications)) {
      throw new Error('Unexpected response format');
    }

    applications = loadedApplications;
    updateStatistics(applications);
    setConnectionState('connected');
    if (applications.length === 0) {
      elements.count.textContent = '0 applications';
      elements.rows.replaceChildren();
      showState('empty');
    } else {
      renderApplications();
    }
    return true;
  } catch {
    setConnectionState('error');
    elements.count.textContent = 'Could not load records';
    elements.errorMessage.textContent = 'Check that the tracker is running, then try again.';
    showState('error');
    return false;
  }
}

elements.retry.addEventListener('click', loadApplications);

function clearFieldError(field) {
  field.input.removeAttribute('aria-invalid');
  field.error.textContent = '';
}

function validateApplicationForm() {
  let firstInvalid = null;
  Object.values(formFields).forEach(clearFieldError);
  elements.formError.hidden = true;
  elements.formError.textContent = '';

  const errors = {
    company: formFields.company.input.value.trim() ? '' : 'Enter a company name.',
    role: formFields.role.input.value.trim() ? '' : 'Enter a job role.',
    applicationDate: /^\d{4}-\d{2}-\d{2}$/.test(formFields.applicationDate.input.value)
      ? '' : 'Choose an application date.',
    status: acceptedStatuses.has(formFields.status.input.value) ? '' : 'Choose a valid application status.',
    jobUrl: ''
  };

  const jobUrl = formFields.jobUrl.input.value.trim();
  if (jobUrl) {
    try {
      const parsedUrl = new URL(jobUrl);
      if (!['http:', 'https:'].includes(parsedUrl.protocol) || !parsedUrl.hostname) {
        errors.jobUrl = 'Enter a valid http or https URL.';
      }
    } catch {
      errors.jobUrl = 'Enter a valid http or https URL.';
    }
  }

  Object.entries(errors).forEach(([name, message]) => {
    if (!message) return;
    const field = formFields[name];
    field.input.setAttribute('aria-invalid', 'true');
    field.error.textContent = message;
    firstInvalid ||= field.input;
  });

  if (firstInvalid) firstInvalid.focus();
  return !firstInvalid;
}

function setSaving(saving) {
  isSaving = saving;
  elements.form.setAttribute('aria-busy', String(saving));
  elements.saveButton.disabled = saving;
  elements.closeDialog.disabled = saving;
  elements.cancelDialog.disabled = saving;
  elements.saveLabel.textContent = saving
    ? 'Saving…'
    : editingApplicationId !== null ? 'Save changes' : 'Save application';
}

function showSuccessToast(message) {
  window.clearTimeout(toastTimeout);
  elements.toastMessage.textContent = message;
  elements.toast.hidden = false;
  toastTimeout = window.setTimeout(() => {
    elements.toast.hidden = true;
  }, 4200);
}

function openApplicationDialog(event) {
  if (elements.dialog.open || isSaving) return;
  editingApplicationId = null;
  elements.form.reset();
  elements.dialogEyebrow.textContent = 'NEW RECORD';
  elements.dialogTitle.textContent = 'Add an application';
  elements.saveLabel.textContent = 'Save application';
  clearDialogErrors();
  activeDialogTrigger = event.currentTarget;
  elements.dialog.showModal();
  window.requestAnimationFrame(() => formFields.company.input.focus());
}

function openApplicationDialogForEdit(application, trigger) {
  if (elements.dialog.open || isSaving) return;
  editingApplicationId = application.id;
  formFields.company.input.value = application.company || '';
  formFields.role.input.value = application.role || '';
  formFields.applicationDate.input.value = application.applicationDate || '';
  formFields.status.input.value = acceptedStatuses.has(application.status) ? application.status : '';
  formFields.jobUrl.input.value = application.jobUrl || '';
  document.querySelector('#notes').value = application.notes || '';
  elements.dialogEyebrow.textContent = 'EDIT RECORD';
  elements.dialogTitle.textContent = 'Edit application';
  elements.saveLabel.textContent = 'Save changes';
  clearDialogErrors();
  activeDialogTrigger = trigger;
  elements.dialog.showModal();
  window.requestAnimationFrame(() => formFields.company.input.focus());
}

function clearDialogErrors() {
  Object.values(formFields).forEach(clearFieldError);
  elements.formError.hidden = true;
  elements.formError.textContent = '';
}

function openDeleteConfirmation(application, trigger) {
  if (elements.deleteDialog.open || isDeleting || elements.dialog.open || isSaving) return;
  pendingDeleteApplication = {
    id: application.id,
    company: application.company || 'Untitled company',
    role: application.role || 'Untitled role'
  };
  activeDeleteTrigger = trigger;
  deleteTargetMissing = false;
  elements.deleteCompany.textContent = pendingDeleteApplication.company;
  elements.deleteRole.textContent = pendingDeleteApplication.role;
  elements.deleteError.hidden = true;
  elements.deleteError.textContent = '';
  elements.confirmDelete.disabled = false;
  elements.confirmDelete.textContent = 'Delete';
  elements.deleteDialog.showModal();
  elements.cancelDelete.focus();
}

function setDeleting(deleting) {
  isDeleting = deleting;
  elements.deleteDialog.setAttribute('aria-busy', String(deleting));
  elements.confirmDelete.disabled = deleting || deleteTargetMissing;
  elements.cancelDelete.disabled = deleting;
  elements.confirmDelete.textContent = deleting ? 'Deleting…' : deleteTargetMissing ? 'Already deleted' : 'Delete';
}

async function confirmDeleteApplication() {
  if (!pendingDeleteApplication || isDeleting || deleteTargetMissing) return;

  const applicationId = pendingDeleteApplication.id;
  setDeleting(true);
  elements.deleteError.hidden = true;
  elements.deleteError.textContent = '';

  try {
    const response = await fetch(`/api/applications/${encodeURIComponent(applicationId)}`, {
      method: 'DELETE',
      headers: { Accept: 'application/json' }
    });

    if (response.status === 404) {
      const refreshed = await loadApplications();
      deleteTargetMissing = true;
      elements.deleteError.textContent = refreshed
        ? 'This application was already deleted. The list has been refreshed.'
        : 'This application no longer exists, but the list could not be refreshed. Try again later.';
      elements.deleteError.hidden = false;
      elements.cancelDelete.focus();
      return;
    }

    if (!response.ok) {
      let message = 'The application could not be deleted. Please try again.';
      try {
        const body = await response.json();
        if (typeof body.error === 'string' && body.error.trim()) message = body.error;
      } catch {
        // Keep the friendly fallback when the server response is not JSON.
      }
      elements.deleteError.textContent = message;
      elements.deleteError.hidden = false;
      return;
    }

    elements.deleteDialog.close();
    const refreshed = await loadApplications();
    const nextAction = !elements.table.hidden
      ? elements.rows.querySelector('.table-edit-button')
      : document.querySelector('.add-application-button');
    nextAction?.focus();
    showSuccessToast(refreshed
      ? 'Application deleted.'
      : 'Application deleted. Refresh the list to see the latest records.');
  } catch {
    elements.deleteError.textContent = 'We couldn’t reach the tracker. The application was not confirmed as deleted; try again.';
    elements.deleteError.hidden = false;
  } finally {
    setDeleting(false);
  }
}

elements.cancelDelete.addEventListener('click', () => elements.deleteDialog.close());
elements.confirmDelete.addEventListener('click', confirmDeleteApplication);
elements.deleteDialog.addEventListener('cancel', (event) => {
  if (isDeleting) event.preventDefault();
});
elements.deleteDialog.addEventListener('close', () => {
  pendingDeleteApplication = null;
  deleteTargetMissing = false;
  elements.deleteError.hidden = true;
  elements.deleteError.textContent = '';
  elements.confirmDelete.textContent = 'Delete';
  elements.confirmDelete.disabled = false;
  elements.cancelDelete.disabled = false;
  if (activeDeleteTrigger?.isConnected) activeDeleteTrigger.focus();
  activeDeleteTrigger = null;
});

document.querySelectorAll('.add-application-button').forEach((button) => {
  button.addEventListener('click', openApplicationDialog);
});

elements.closeDialog.addEventListener('click', () => elements.dialog.close());
elements.cancelDialog.addEventListener('click', () => elements.dialog.close());
elements.dialog.addEventListener('cancel', (event) => {
  if (isSaving) event.preventDefault();
});
elements.dialog.addEventListener('click', (event) => {
  if (event.target === elements.dialog && !isSaving) elements.dialog.close();
});
elements.dialog.addEventListener('close', () => {
  elements.form.reset();
  clearDialogErrors();
  editingApplicationId = null;
  elements.dialogEyebrow.textContent = 'NEW RECORD';
  elements.dialogTitle.textContent = 'Add an application';
  elements.saveLabel.textContent = 'Save application';
  if (activeDialogTrigger?.isConnected) activeDialogTrigger.focus();
  activeDialogTrigger = null;
});

Object.values(formFields).forEach((field) => {
  field.input.addEventListener('input', () => {
    if (field.input.getAttribute('aria-invalid') === 'true') clearFieldError(field);
    elements.formError.hidden = true;
  });
  field.input.addEventListener('change', () => {
    if (field.input.getAttribute('aria-invalid') === 'true') clearFieldError(field);
    elements.formError.hidden = true;
  });
});

elements.form.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (isSaving || !validateApplicationForm()) return;

  const isEditing = editingApplicationId !== null;
  const editedId = editingApplicationId;
  const requestPath = isEditing
    ? `/api/applications/${encodeURIComponent(editingApplicationId)}`
    : '/api/applications';
  setSaving(true);
  const payload = {
    company: formFields.company.input.value.trim(),
    role: formFields.role.input.value.trim(),
    applicationDate: formFields.applicationDate.input.value,
    status: formFields.status.input.value,
    jobUrl: formFields.jobUrl.input.value.trim() || null,
    notes: document.querySelector('#notes').value.trim() || null
  };

  try {
    const response = await fetch(requestPath, {
      method: isEditing ? 'PUT' : 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json'
      },
      body: JSON.stringify(payload)
    });

    if (!response.ok) {
      let message = isEditing
        ? 'The application could not be updated. Please try again.'
        : 'The application could not be saved. Please try again.';
      try {
        const body = await response.json();
        if (typeof body.error === 'string' && body.error.trim()) message = body.error;
      } catch {
        // Keep the friendly fallback when the server response is not JSON.
      }
      elements.formError.textContent = message;
      elements.formError.hidden = false;
      return;
    }

    elements.dialog.close();
    const refreshed = await loadApplications();
    if (refreshed && isEditing) {
      const updatedEditButton = [...elements.rows.querySelectorAll('.table-edit-button')]
        .find((button) => button.dataset.applicationId === String(editedId));
      updatedEditButton?.focus();
    }
    showSuccessToast(refreshed
      ? (isEditing ? 'Application changes saved.' : 'Application added to your ledger.')
      : (isEditing ? 'Changes saved. Refresh the list to see them.' : 'Application saved. Refresh the list to see it.'));
  } catch {
    elements.formError.textContent = isEditing
      ? 'We couldn’t reach the tracker. Your changes are still here; try again.'
      : 'We couldn’t reach the tracker. Check your connection and try again.';
    elements.formError.hidden = false;
  } finally {
    setSaving(false);
  }
});

loadApplications();
