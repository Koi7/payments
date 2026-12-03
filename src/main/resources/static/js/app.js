import {
    ApiError,
    addEmail,
    addPhone,
    createTransfer,
    deleteEmail,
    deletePhone,
    describeError,
    describeErrorWithFields,
    getProfile,
    getPublicUser,
    login,
    onUnauthorized,
    replaceEmail,
    replacePhone,
    searchUsers,
} from "./api.js";
import { createInitialState, clearSession, getToken, saveToken } from "./state.js";
import { formatMoney, formatDateTime, joinValues, normalizeAmount } from "./format.js";

const state = createInitialState();
const els = {};
const TAB_ORDER = ["profile", "search", "contacts", "transfer"];

let searchAbortController = null;
let noticeTimer = null;
let lastPublicCardTrigger = null;
let publicCardUser = null;
let pendingContact = null;

function byId(id) {
    const element = document.getElementById(id);
    if (!element) {
        throw new Error(`Не найден элемент интерфейса: ${id}`);
    }
    return element;
}

function cacheElements() {
    els.loginView = byId("login-view");
    els.appView = byId("app-view");
    els.loginForm = byId("login-form");
    els.loginInput = byId("login-input");
    els.loginPassword = byId("login-password");
    els.loginSubmit = byId("login-submit");
    els.loginSubmitText = byId("login-submit-text");
    els.loginSpinner = byId("login-spinner");
    els.loginError = byId("login-error");

    els.headerUser = byId("header-user");
    els.logoutButton = byId("logout-button");
    els.skipLink = byId("skip-link");
    els.appMain = byId("app-main");
    els.globalNotice = byId("global-notice");
    els.globalNoticeText = byId("global-notice-text");
    els.noticeClose = byId("notice-close");
    els.tabs = byId("tabs");

    els.profileBalance = byId("profile-balance");
    els.profileName = byId("profile-name");
    els.profileDob = byId("profile-dob");
    els.profileEmails = byId("profile-emails");
    els.profilePhones = byId("profile-phones");
    els.profileManageContacts = byId("profile-manage-contacts");

    els.searchForm = byId("search-form");
    els.searchHint = byId("search-hint");
    els.searchName = byId("search-name");
    els.searchDate = byId("search-date");
    els.searchPhone = byId("search-phone");
    els.searchEmail = byId("search-email");
    els.searchSubmit = byId("search-submit");
    els.searchReset = byId("search-reset");
    els.searchError = byId("search-error");
    els.searchStatus = byId("search-status");
    els.searchSummary = byId("search-summary");
    els.searchResults = byId("search-results");
    els.searchPagination = byId("search-pagination");
    els.searchPrev = byId("search-prev");
    els.searchPageInfo = byId("search-page-info");
    els.searchNext = byId("search-next");
    els.searchResultTemplate = byId("search-result-template");

    els.contactEmails = byId("contact-emails");
    els.contactPhones = byId("contact-phones");
    els.contactRowTemplate = byId("contact-row-template");
    els.emailAddForm = byId("email-add-form");
    els.emailAddInput = byId("email-add-input");
    els.emailAddButton = byId("email-add-button");
    els.emailAddError = byId("email-add-error");
    els.phoneAddForm = byId("phone-add-form");
    els.phoneAddInput = byId("phone-add-input");
    els.phoneAddButton = byId("phone-add-button");
    els.phoneAddError = byId("phone-add-error");

    els.transferForm = byId("transfer-form");
    els.transferRecipient = byId("transfer-recipient");
    els.transferRecipientContacts = byId("transfer-recipient-contacts");
    els.transferFindRecipient = byId("transfer-find-recipient");
    els.transferAmount = byId("transfer-amount");
    els.transferBalanceHint = byId("transfer-balance-hint");
    els.transferError = byId("transfer-error");
    els.transferSubmit = byId("transfer-submit");
    els.transferReset = byId("transfer-reset");
    els.transferResult = byId("transfer-result");
    els.transferResultTitle = byId("transfer-result-title");
    els.transferResultBody = byId("transfer-result-body");

    els.publicCardDialog = byId("public-card-dialog");
    els.publicCardTitle = byId("public-card-title");
    els.publicCardBody = byId("public-card-body");
    els.publicCardTransfer = byId("public-card-transfer");
    els.publicCardClose = byId("public-card-close");
    els.publicCardCancel = byId("public-card-cancel");

    els.contactDialog = byId("contact-dialog");
    els.contactDialogForm = byId("contact-dialog-form");
    els.contactDialogTitle = byId("contact-dialog-title");
    els.contactDialogLabel = byId("contact-dialog-label");
    els.contactDialogInput = byId("contact-dialog-input");
    els.contactDialogError = byId("contact-dialog-error");
    els.contactDialogSave = byId("contact-dialog-save");
    els.contactDialogClose = byId("contact-dialog-close");
    els.contactDialogCancel = byId("contact-dialog-cancel");

    TAB_ORDER.forEach((tab) => {
        els[`tab-${tab}`] = byId(`tab-${tab}`);
        els[`panel-${tab}`] = byId(`panel-${tab}`);
    });
}

function bindEvents() {
    els.loginForm.addEventListener("submit", handleLogin);
    els.logoutButton.addEventListener("click", handleLogout);
    els.noticeClose.addEventListener("click", hideNotice);

    els.tabs.addEventListener("click", (event) => {
        const button = event.target.closest(".tab-link");
        if (button) {
            switchTab(button.dataset.tab);
        }
    });
    els.tabs.addEventListener("keydown", handleTabKeys);
    els.profileManageContacts.addEventListener("click", () => switchTab("contacts"));

    els.searchForm.addEventListener("submit", handleSearchSubmit);
    els.searchReset.addEventListener("click", resetSearch);
    els.searchPrev.addEventListener("click", () => goToPage(-1));
    els.searchNext.addEventListener("click", () => goToPage(1));
    els.searchResults.addEventListener("click", handleSearchResultClick);

    els.emailAddForm.addEventListener("submit", (event) => handleAddContact(event, "email"));
    els.phoneAddForm.addEventListener("submit", (event) => handleAddContact(event, "phone"));
    els.contactEmails.addEventListener("click", handleContactListClick);
    els.contactPhones.addEventListener("click", handleContactListClick);

    els.contactDialogForm.addEventListener("submit", handleContactDialogSubmit);
    els.contactDialogClose.addEventListener("click", closeContactDialog);
    els.contactDialogCancel.addEventListener("click", closeContactDialog);
    els.contactDialog.addEventListener("close", () => {
        pendingContact = null;
        state.contacts.mode = "add";
        state.contacts.contactId = null;
        state.contacts.value = "";
        state.contacts.fieldErrors = {};
    });

    els.transferForm.addEventListener("submit", handleTransferSubmit);
    els.transferFindRecipient.addEventListener("click", startRecipientSelection);
    els.transferReset.addEventListener("click", resetTransfer);
    els.transferAmount.addEventListener("input", handleAmountInput);

    els.publicCardClose.addEventListener("click", closePublicCard);
    els.publicCardCancel.addEventListener("click", closePublicCard);
    els.publicCardTransfer.addEventListener("click", choosePublicCardRecipient);
    els.publicCardDialog.addEventListener("close", () => {
        publicCardUser = null;
    });
}

function init() {
    cacheElements();
    bindEvents();
    onUnauthorized(handleUnauthorized);

    if (getToken()) {
        restoreSession();
    } else {
        showLogin();
    }
}

async function restoreSession() {
    showLogin();
    setLoginBusy(true, "Проверка…");
    try {
        const profile = await getProfile({ handleUnauthorized: false });
        resetState();
        state.profile = profile;
        state.session = { token: getToken(), userId: profile.id };
        showApp();
        switchTab("profile", { focus: false });
    } catch (error) {
        clearSession();
        state.profile = null;
        if (error instanceof ApiError && error.status === 401) {
            showLogin();
        } else {
            showLogin(describeError(error));
        }
    } finally {
        setLoginBusy(false);
    }
}

async function handleLogin(event) {
    event.preventDefault();
    if (els.loginSubmit.disabled) {
        return;
    }

    const loginValue = els.loginInput.value.trim();
    const password = els.loginPassword.value;
    if (!loginValue || !password) {
        setLoginError("Введите логин и пароль.");
        return;
    }

    setLoginError("");
    setLoginBusy(true, "Вход…");
    try {
        const tokenResponse = await login(loginValue, password);
        saveToken(tokenResponse.accessToken);
        const profile = await getProfile({ handleUnauthorized: false });
        resetState();
        state.profile = profile;
        state.session = { token: tokenResponse.accessToken, userId: profile.id };
        els.loginForm.reset();
        showApp();
        switchTab("profile", { focus: false });
        showNotice("success", `Вы вошли как ${profile.name}.`);
    } catch (error) {
        clearSession();
        state.profile = null;
        if (error instanceof ApiError && error.code === "INVALID_CREDENTIALS") {
            setLoginError("Неверный логин или пароль.");
        } else if (error instanceof ApiError && error.status === 401) {
            setLoginError("Не удалось подтвердить вход. Попробуйте снова.");
        } else if (error instanceof ApiError && error.code === "VALIDATION_ERROR") {
            setLoginError("Проверьте формат логина и пароля.");
        } else {
            setLoginError(describeError(error));
        }
    } finally {
        setLoginBusy(false);
    }
}

function handleLogout() {
    clearSession();
    if (searchAbortController) {
        searchAbortController.abort();
        searchAbortController = null;
    }
    resetState();
    showLogin();
}

function handleUnauthorized() {
    clearSession();
    if (searchAbortController) {
        searchAbortController.abort();
        searchAbortController = null;
    }
    if (state.view === "login") {
        return;
    }
    resetState();
    showLogin("Сессия истекла. Войдите снова.");
}

function setLoginBusy(busy, label) {
    els.loginSubmit.disabled = busy;
    els.loginSpinner.hidden = !busy;
    els.loginSubmitText.textContent = busy ? label || "Вход…" : "Войти";
    els.loginForm.setAttribute("aria-busy", busy ? "true" : "false");
}

function setLoginError(message) {
    if (!message) {
        els.loginError.hidden = true;
        els.loginError.textContent = "";
        return;
    }
    els.loginError.textContent = message;
    els.loginError.hidden = false;
}

function showLogin(message) {
    state.view = "login";
    state.notice = null;
    els.appView.hidden = true;
    els.loginView.hidden = false;
    els.skipLink.hidden = true;
    els.loginPassword.value = "";
    setLoginError(message || "");
    renderProfile();
    renderContacts();
    renderSearch();
    updateTransferView();
    renderNotice();
    closePublicCard({ restoreFocus: false });
    closeContactDialog();
    document.title = "Вход — Банковский демо-сервис";
    window.setTimeout(() => els.loginInput.focus(), 0);
}

function showApp() {
    state.view = "app";
    els.loginView.hidden = true;
    els.appView.hidden = false;
    els.skipLink.hidden = false;
    renderProfile();
    renderContacts();
    renderSearch();
    updateTransferView();
    renderNotice();
    document.title = "Личный кабинет — Банковский демо-сервис";
    els.appMain.focus({ preventScroll: true });
}

function resetState() {
    const fresh = createInitialState();
    state.session = null;
    state.profile = null;
    state.activeTab = fresh.activeTab;
    state.notice = null;
    state.search = fresh.search;
    state.contacts = fresh.contacts;
    state.transfer = fresh.transfer;
    clearTimeout(noticeTimer);
}

function switchTab(tab, options = {}) {
    if (!TAB_ORDER.includes(tab)) {
        return;
    }
    state.activeTab = tab;

    TAB_ORDER.forEach((name) => {
        const isActive = name === tab;
        const button = els[`tab-${name}`];
        const panel = els[`panel-${name}`];
        button.classList.toggle("active", isActive);
        button.setAttribute("aria-selected", isActive ? "true" : "false");
        button.tabIndex = isActive ? 0 : -1;
        panel.hidden = !isActive;
    });

    if (tab === "profile") {
        renderProfile();
    } else if (tab === "search") {
        renderSearch();
    } else if (tab === "contacts") {
        renderContacts();
    } else if (tab === "transfer") {
        updateTransferView();
    }

    if (options.focus !== false) {
        els[`panel-${tab}`].focus({ preventScroll: true });
    }
}

function handleTabKeys(event) {
    if (!["ArrowRight", "ArrowLeft", "Home", "End"].includes(event.key)) {
        return;
    }
    event.preventDefault();
    let index = TAB_ORDER.indexOf(state.activeTab);
    if (event.key === "ArrowRight") {
        index = (index + 1) % TAB_ORDER.length;
    } else if (event.key === "ArrowLeft") {
        index = (index - 1 + TAB_ORDER.length) % TAB_ORDER.length;
    } else if (event.key === "Home") {
        index = 0;
    } else if (event.key === "End") {
        index = TAB_ORDER.length - 1;
    }
    const nextTab = TAB_ORDER[index];
    switchTab(nextTab, { focus: false });
    els[`tab-${nextTab}`].focus();
}

function renderProfile() {
    const profile = state.profile;
    if (!profile) {
        els.headerUser.textContent = "—";
        els.profileName.textContent = "—";
        els.profileDob.textContent = "—";
        els.profileEmails.textContent = "—";
        els.profilePhones.textContent = "—";
        els.profileBalance.textContent = "—";
        updateTransferBalanceHint();
        return;
    }

    els.headerUser.textContent = profile.name ? `Вы вошли как ${profile.name}` : "Вы вошли";
    els.profileName.textContent = profile.name || "—";
    els.profileDob.textContent = profile.dateOfBirth || "—";
    els.profileEmails.textContent = joinValues(profile.emails, (item) => item.email);
    els.profilePhones.textContent = joinValues(profile.phones, (item) => item.phone);
    els.profileBalance.textContent = formatMoney(profile.balance);
    updateTransferBalanceHint();
}

function renderContacts() {
    const busy = state.contacts.status === "saving";
    renderContactList(
        els.contactEmails,
        state.profile ? state.profile.emails : [],
        "email",
        "Пока нет email.",
        busy,
    );
    renderContactList(
        els.contactPhones,
        state.profile ? state.profile.phones : [],
        "phone",
        "Пока нет телефонов.",
        busy,
    );
    els.emailAddButton.disabled = busy;
    els.phoneAddButton.disabled = busy;
}

function renderContactList(listElement, contacts, type, emptyText, busy) {
    listElement.replaceChildren();
    if (!Array.isArray(contacts) || contacts.length === 0) {
        const empty = document.createElement("li");
        empty.className = "list-group-item px-0 text-muted";
        empty.textContent = emptyText;
        listElement.append(empty);
        return;
    }

    contacts.forEach((contact) => {
        const fragment = els.contactRowTemplate.content.cloneNode(true);
        const value = fragment.querySelector(".contact-value");
        value.textContent = contact[type];
        const replaceButton = fragment.querySelector(".contact-replace");
        replaceButton.dataset.type = type;
        replaceButton.dataset.id = String(contact.id);
        replaceButton.disabled = busy;
        const deleteButton = fragment.querySelector(".contact-delete");
        deleteButton.dataset.type = type;
        deleteButton.dataset.id = String(contact.id);
        deleteButton.disabled = busy;
        listElement.append(fragment);
    });
}

function handleContactListClick(event) {
    const button = event.target.closest("button");
    if (!button || button.disabled) {
        return;
    }
    const type = button.dataset.type;
    const contactId = Number(button.dataset.id);
    const contacts = type === "email"
        ? state.profile && state.profile.emails
        : state.profile && state.profile.phones;
    if (!Array.isArray(contacts)) {
        return;
    }
    const contact = contacts.find((item) => Number(item.id) === contactId);
    if (!contact) {
        return;
    }

    if (button.classList.contains("contact-replace")) {
        openContactDialog(type, contact);
    } else if (button.classList.contains("contact-delete")) {
        requestContactDelete(type, contact);
    }
}

async function requestContactDelete(type, contact) {
    if (state.contacts.status === "saving") {
        return;
    }
    const label = type === "email" ? "email" : "телефон";
    const value = type === "email" ? contact.email : contact.phone;
    if (!window.confirm(`Удалить ${label} ${value}?`)) {
        return;
    }

    state.contacts.type = type;
    state.contacts.contactId = contact.id;
    state.contacts.value = value;
    state.contacts.fieldErrors = {};
    setContactBusy(true);
    try {
        if (type === "email") {
            await deleteEmail(contact.id);
        } else {
            await deletePhone(contact.id);
        }
        await refreshProfile();
        showNotice("success", `${type === "email" ? "Email" : "Телефон"} удалён.`);
    } catch (error) {
        if (!(error instanceof ApiError && error.status === 401)) {
            showNotice("error", describeErrorWithFields(error));
        }
    } finally {
        setContactBusy(false);
    }
}

async function handleAddContact(event, type) {
    event.preventDefault();
    if (state.contacts.status === "saving") {
        return;
    }
    const isEmail = type === "email";
    const input = isEmail ? els.emailAddInput : els.phoneAddInput;
    const errorBox = isEmail ? els.emailAddError : els.phoneAddError;
    const value = input.value.trim();
    clearFormError(errorBox);

    if (!value) {
        showFormError(errorBox, isEmail ? "Введите email." : "Введите телефон.");
        input.focus();
        return;
    }

    state.contacts.type = type;
    state.contacts.mode = "add";
    state.contacts.contactId = null;
    state.contacts.value = value;
    state.contacts.fieldErrors = {};
    setContactBusy(true);
    try {
        if (isEmail) {
            await addEmail(value);
        } else {
            await addPhone(value);
        }
        input.value = "";
        state.contacts.value = "";
        await refreshProfile();
        showNotice("success", isEmail ? "Email добавлен." : "Телефон добавлен.");
    } catch (error) {
        if (!(error instanceof ApiError && error.status === 401)) {
            state.contacts.fieldErrors = collectFieldErrors(error);
            showFormError(errorBox, describeErrorWithFields(error));
        }
    } finally {
        setContactBusy(false);
    }
}

function collectFieldErrors(error) {
    const result = {};
    if (error instanceof ApiError && Array.isArray(error.fieldErrors)) {
        error.fieldErrors.forEach((item) => {
            if (item && item.field) {
                result[item.field] = item.message || "invalid";
            }
        });
    }
    return result;
}

function setContactBusy(busy) {
    state.contacts.status = busy ? "saving" : "idle";
    renderContacts();
}

function openContactDialog(type, contact) {
    pendingContact = { type, id: contact.id };
    const isEmail = type === "email";
    const value = isEmail ? contact.email : contact.phone;
    state.contacts.type = type;
    state.contacts.mode = "replace";
    state.contacts.contactId = contact.id;
    state.contacts.value = value || "";
    state.contacts.fieldErrors = {};
    els.contactDialogTitle.textContent = isEmail ? "Заменить email" : "Заменить телефон";
    els.contactDialogLabel.textContent = isEmail ? "Новый email" : "Новый телефон";
    els.contactDialogInput.type = isEmail ? "email" : "tel";
    els.contactDialogInput.maxLength = isEmail ? 200 : 20;
    els.contactDialogInput.placeholder = isEmail ? "name@example.com" : "+7 (900) 555-44-33";
    els.contactDialogInput.value = value || "";
    els.contactDialogSave.disabled = false;
    clearFormError(els.contactDialogError);
    if (!els.contactDialog.open) {
        els.contactDialog.showModal();
    }
    els.contactDialogInput.focus();
    els.contactDialogInput.select();
}

function closeContactDialog() {
    pendingContact = null;
    state.contacts.mode = "add";
    state.contacts.contactId = null;
    state.contacts.value = "";
    state.contacts.fieldErrors = {};
    if (els.contactDialog && els.contactDialog.open) {
        els.contactDialog.close();
    }
}

async function handleContactDialogSubmit(event) {
    event.preventDefault();
    if (!pendingContact || state.contacts.status === "saving") {
        return;
    }
    const contact = { ...pendingContact };
    const value = els.contactDialogInput.value.trim();
    clearFormError(els.contactDialogError);
    state.contacts.type = contact.type;
    state.contacts.mode = "replace";
    state.contacts.contactId = contact.id;
    state.contacts.value = value;
    state.contacts.fieldErrors = {};
    if (!value) {
        showFormError(els.contactDialogError, "Введите новое значение контакта.");
        els.contactDialogInput.focus();
        return;
    }

    els.contactDialogSave.disabled = true;
    setContactBusy(true);
    try {
        if (contact.type === "email") {
            await replaceEmail(contact.id, value);
        } else {
            await replacePhone(contact.id, value);
        }
        closeContactDialog();
        await refreshProfile();
        showNotice("success", contact.type === "email" ? "Email заменён." : "Телефон заменён.");
    } catch (error) {
        if (!(error instanceof ApiError && error.status === 401)) {
            state.contacts.fieldErrors = collectFieldErrors(error);
            showFormError(els.contactDialogError, describeErrorWithFields(error));
        }
    } finally {
        if (els.contactDialog) {
            els.contactDialogSave.disabled = false;
        }
        setContactBusy(false);
    }
}

function showFormError(element, message) {
    element.textContent = message;
    element.hidden = false;
}

function clearFormError(element) {
    element.textContent = "";
    element.hidden = true;
}

function readSearchFilters() {
    return {
        name: els.searchName.value.trim(),
        dateOfBirth: els.searchDate.value,
        phone: els.searchPhone.value.trim(),
        email: els.searchEmail.value.trim(),
    };
}

function handleSearchSubmit(event) {
    event.preventDefault();
    state.search.filters = readSearchFilters();
    state.search.page = 0;
    performSearch();
}

function resetSearch() {
    els.searchName.value = "";
    els.searchDate.value = "";
    els.searchPhone.value = "";
    els.searchEmail.value = "";
    state.search.filters = { name: "", dateOfBirth: "", phone: "", email: "" };
    state.search.items = [];
    state.search.page = 0;
    state.search.totalElements = 0;
    state.search.totalPages = 0;
    state.search.first = true;
    state.search.last = true;
    state.search.status = "idle";
    state.search.error = null;
    renderSearch();
    els.searchName.focus();
}

function goToPage(delta) {
    const nextPage = state.search.page + delta;
    if (nextPage < 0 || nextPage >= state.search.totalPages) {
        return;
    }
    state.search.page = nextPage;
    performSearch();
}

async function performSearch() {
    if (searchAbortController) {
        searchAbortController.abort();
    }
    const controller = new AbortController();
    searchAbortController = controller;

    state.search.status = "loading";
    state.search.error = null;
    renderSearch();

    try {
        const page = await searchUsers({
            ...state.search.filters,
            page: state.search.page,
            size: state.search.size,
        }, controller.signal);

        if (controller.signal.aborted) {
            return;
        }
        state.search.items = Array.isArray(page.content) ? page.content : [];
        state.search.page = Number.isInteger(page.page) ? page.page : state.search.page;
        state.search.totalElements = Number(page.totalElements) || 0;
        state.search.totalPages = Number(page.totalPages) || 0;
        state.search.first = Boolean(page.first);
        state.search.last = Boolean(page.last);
        state.search.status = state.search.items.length === 0 ? "empty" : "success";
    } catch (error) {
        if (error.name === "AbortError") {
            return;
        }
        if (error instanceof ApiError && error.status === 401) {
            return;
        }
        state.search.items = [];
        state.search.status = "error";
        state.search.error = describeErrorWithFields(error);
    } finally {
        if (searchAbortController === controller) {
            searchAbortController = null;
        }
        if (state.view === "app") {
            renderSearch();
        }
    }
}

function renderSearch() {
    const search = state.search;
    els.searchHint.hidden = !search.selecting;
    els.searchResults.setAttribute("aria-busy", search.status === "loading" ? "true" : "false");
    clearFormError(els.searchError);

    if (search.status === "loading") {
        els.searchStatus.textContent = "Ищем пользователей…";
        els.searchSummary.textContent = "";
        els.searchResults.replaceChildren();
        els.searchPagination.hidden = true;
        els.searchPrev.disabled = true;
        els.searchNext.disabled = true;
        return;
    }

    if (search.status === "error") {
        els.searchStatus.textContent = "";
        els.searchSummary.textContent = "";
        els.searchResults.replaceChildren();
        els.searchPagination.hidden = true;
        showFormError(els.searchError, search.error || "Не удалось выполнить поиск.");
        return;
    }

    if (search.status === "empty") {
        els.searchStatus.textContent = "Ничего не найдено.";
        els.searchSummary.textContent = "Найдено: 0.";
        els.searchResults.replaceChildren(createEmptyState("Пользователи не найдены. Измените фильтры и попробуйте снова."));
        els.searchPagination.hidden = true;
        return;
    }

    if (search.status === "success") {
        els.searchStatus.textContent = search.selecting
            ? "Выберите получателя из результатов."
            : "Результаты поиска.";
        els.searchSummary.textContent = `Найдено: ${search.totalElements}.`;
        renderSearchResults(search.items);
        els.searchPagination.hidden = search.totalElements === 0;
        els.searchPageInfo.textContent = `Страница ${search.page + 1} из ${Math.max(search.totalPages, 1)}`;
        els.searchPrev.disabled = search.page <= 0;
        els.searchNext.disabled = search.last || search.page >= search.totalPages - 1;
        return;
    }

    els.searchStatus.textContent = "Задайте фильтры и нажмите «Найти».";
    els.searchSummary.textContent = "";
    els.searchResults.replaceChildren();
    els.searchPagination.hidden = true;
}

function renderSearchResults(items) {
    els.searchResults.replaceChildren();
    items.forEach((user) => {
        const fragment = els.searchResultTemplate.content.cloneNode(true);
        fragment.querySelector(".result-name").textContent = user.name || "Без имени";
        fragment.querySelector(".result-dob").textContent = user.dateOfBirth || "—";
        fragment.querySelector(".result-emails").textContent = joinValues(user.emails, (item) => item.email);
        fragment.querySelector(".result-phones").textContent = joinValues(user.phones, (item) => item.phone);
        const openButton = fragment.querySelector(".result-open");
        openButton.dataset.userId = String(user.id);
        const transferButton = fragment.querySelector(".result-transfer");
        transferButton.dataset.userId = String(user.id);
        transferButton.textContent = state.search.selecting ? "Выбрать получателем" : "Перевести";
        els.searchResults.append(fragment);
    });
}

function handleSearchResultClick(event) {
    const button = event.target.closest("button");
    if (!button) {
        return;
    }
    const userId = Number(button.dataset.userId);
    const user = state.search.items.find((item) => Number(item.id) === userId);
    if (!user) {
        return;
    }
    if (button.classList.contains("result-transfer")) {
        selectRecipient(user);
    } else if (button.classList.contains("result-open")) {
        openPublicCard(user);
    }
}

function createEmptyState(text) {
    const column = document.createElement("div");
    column.className = "col-12";
    const box = document.createElement("div");
    box.className = "alert alert-light border text-center mb-0";
    box.textContent = text;
    column.append(box);
    return column;
}

async function openPublicCard(user) {
    lastPublicCardTrigger = document.activeElement;
    publicCardUser = null;
    els.publicCardTitle.textContent = user && user.name ? user.name : "Публичная карточка";
    els.publicCardBody.replaceChildren(createMessage("Загрузка карточки…"));
    els.publicCardTransfer.disabled = true;
    if (!els.publicCardDialog.open) {
        els.publicCardDialog.showModal();
    }

    try {
        const freshUser = await getPublicUser(user.id);
        publicCardUser = freshUser;
        els.publicCardTitle.textContent = freshUser.name || "Публичная карточка";
        renderPublicCard(freshUser);
        els.publicCardTransfer.disabled = false;
    } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
            closePublicCard({ restoreFocus: false });
            return;
        }
        els.publicCardBody.replaceChildren(
            createMessage(describeErrorWithFields(error), "alert alert-danger mb-0"),
        );
    }
}

function renderPublicCard(user) {
    const list = createDefinitionList([
        ["Имя", user.name || "—"],
        ["Дата рождения", user.dateOfBirth || "—"],
        ["Email", joinValues(user.emails, (item) => item.email)],
        ["Телефоны", joinValues(user.phones, (item) => item.phone)],
    ]);
    els.publicCardBody.replaceChildren(list);
}

function choosePublicCardRecipient() {
    if (publicCardUser) {
        selectRecipient(publicCardUser);
    }
}

function closePublicCard(options = {}) {
    publicCardUser = null;
    if (els.publicCardDialog && els.publicCardDialog.open) {
        els.publicCardDialog.close();
    }
    if (options.restoreFocus !== false && lastPublicCardTrigger && document.contains(lastPublicCardTrigger)) {
        lastPublicCardTrigger.focus({ preventScroll: true });
    }
    lastPublicCardTrigger = null;
}

function startRecipientSelection() {
    state.search.selecting = true;
    switchTab("search");
    if (state.search.status === "idle") {
        state.search.page = 0;
        performSearch();
    } else {
        renderSearch();
    }
    els.searchName.focus();
}

function selectRecipient(user) {
    if (!user || !user.id) {
        return;
    }
    const previousId = state.transfer.recipient ? Number(state.transfer.recipient.id) : null;
    state.transfer.recipient = {
        id: user.id,
        name: user.name,
        dateOfBirth: user.dateOfBirth,
        emails: Array.isArray(user.emails) ? user.emails : [],
        phones: Array.isArray(user.phones) ? user.phones : [],
    };
    if (previousId !== Number(user.id)) {
        invalidateTransferState();
    }
    state.search.selecting = false;
    closePublicCard({ restoreFocus: false });
    switchTab("transfer");
    updateTransferView();
    els.transferAmount.focus();
    showNotice("info", `Получатель выбран: ${user.name}.`);
}

function invalidateTransferState() {
    state.transfer.idempotencyKey = null;
    state.transfer.keyRecipientId = null;
    state.transfer.keyAmount = null;
    state.transfer.status = "idle";
    state.transfer.result = null;
    state.transfer.error = null;
}

function handleAmountInput() {
    const normalized = normalizeAmount(els.transferAmount.value);
    if (state.transfer.result) {
        state.transfer.result = null;
        state.transfer.status = "idle";
    }
    if (state.transfer.idempotencyKey && state.transfer.keyAmount !== normalized) {
        state.transfer.idempotencyKey = null;
        state.transfer.keyRecipientId = null;
        state.transfer.keyAmount = null;
    }
    state.transfer.error = null;
    updateTransferView();
}

function updateTransferBalanceHint() {
    if (!els.transferBalanceHint) {
        return;
    }
    els.transferBalanceHint.textContent = state.profile
        ? `Доступно на вашем счёте: ${formatMoney(state.profile.balance)}`
        : "";
}

function updateTransferView() {
    const recipient = state.transfer.recipient;
    const submitting = state.transfer.status === "submitting";

    els.transferRecipient.textContent = recipient ? recipient.name || `Пользователь №${recipient.id}` : "Не выбран";
    els.transferRecipientContacts.textContent = recipient
        ? [
            joinValues(recipient.emails, (item) => item.email),
            joinValues(recipient.phones, (item) => item.phone),
        ].filter((value) => value && value !== "—").join(" · ") || "Контакты не указаны."
        : "Найдите получателя по email, телефону или имени.";
    els.transferFindRecipient.textContent = recipient ? "Изменить получателя" : "Найти получателя";

    updateTransferBalanceHint();

    if (state.transfer.error) {
        showFormError(els.transferError, state.transfer.error);
    } else {
        clearFormError(els.transferError);
    }

    els.transferSubmit.disabled = submitting;
    els.transferSubmit.textContent = submitting ? "Перевод выполняется…" : "Перевести";
    els.transferForm.setAttribute("aria-busy", submitting ? "true" : "false");
    els.transferReset.hidden = !(state.transfer.result
        || state.transfer.status === "success"
        || state.transfer.status === "error");

    renderTransferResult();
}

function renderTransferResult() {
    const result = state.transfer.result;
    if (!result) {
        els.transferResult.hidden = true;
        els.transferResultBody.replaceChildren();
        return;
    }

    els.transferResult.hidden = false;
    els.transferResultTitle.textContent = result.replayed
        ? "Перевод уже был выполнен"
        : "Перевод выполнен";
    const recipientName = state.transfer.recipient && state.transfer.recipient.name
        ? state.transfer.recipient.name
        : `Пользователь №${result.toUserId}`;
    const details = createDefinitionList([
        ["Получатель", recipientName],
        ["Сумма", formatMoney(result.amount)],
        ["Дата", formatDateTime(result.createdAt)],
        ["Номер перевода", String(result.id)],
    ]);
    const note = document.createElement("p");
    note.className = "small text-muted mt-3 mb-0";
    note.textContent = result.replayed
        ? "Повторная отправка не создала второй перевод: деньги не списывались повторно."
        : "Баланс обновлён. Получатель видит поступление в своём профиле.";
    els.transferResultBody.replaceChildren(details, note);
}

async function handleTransferSubmit(event) {
    event.preventDefault();
    if (state.transfer.status === "submitting") {
        return;
    }

    const recipient = state.transfer.recipient;
    if (!recipient) {
        state.transfer.error = "Выберите получателя через поиск.";
        updateTransferView();
        els.transferFindRecipient.focus();
        return;
    }

    const rawAmount = els.transferAmount.value.trim().replace(",", ".");
    if (!rawAmount) {
        state.transfer.error = "Введите сумму перевода.";
        updateTransferView();
        els.transferAmount.focus();
        return;
    }
    const amountNumber = Number(rawAmount);
    if (!Number.isFinite(amountNumber) || amountNumber <= 0) {
        state.transfer.error = "Сумма должна быть больше нуля.";
        updateTransferView();
        els.transferAmount.focus();
        return;
    }
    if (!/^\d+(\.\d{1,2})?$/.test(rawAmount)) {
        state.transfer.error = "Введите сумму с не более чем двумя знаками после запятой.";
        updateTransferView();
        els.transferAmount.focus();
        return;
    }
    if (amountNumber > 1000000000) {
        state.transfer.error = "Сумма не должна превышать 1 000 000 000,00 ₽.";
        updateTransferView();
        els.transferAmount.focus();
        return;
    }

    const normalizedAmount = amountNumber.toFixed(2);
    state.transfer.amount = normalizedAmount;
    state.transfer.error = null;

    if (!state.transfer.idempotencyKey
        || state.transfer.keyRecipientId !== Number(recipient.id)
        || state.transfer.keyAmount !== normalizedAmount) {
        state.transfer.idempotencyKey = createIdempotencyKey();
        state.transfer.keyRecipientId = Number(recipient.id);
        state.transfer.keyAmount = normalizedAmount;
    }

    state.transfer.status = "submitting";
    updateTransferView();

    try {
        const result = await createTransfer(recipient.id, amountNumber, state.transfer.idempotencyKey);
        state.transfer.result = result;
        state.transfer.status = "success";
        els.transferAmount.value = normalizedAmount;
        try {
            await refreshProfile();
        } catch (refreshError) {
            if (!(refreshError instanceof ApiError && refreshError.status === 401)) {
                showNotice("info", "Перевод выполнен, но баланс не удалось обновить. Обновите страницу.");
            }
        }
        showNotice("success", result.replayed
            ? "Этот перевод уже был выполнен ранее. Деньги не списаны повторно."
            : "Перевод выполнен.");
    } catch (error) {
        if (!(error instanceof ApiError && error.status === 401)) {
            state.transfer.status = "error";
            state.transfer.error = describeErrorWithFields(error);
        }
    } finally {
        updateTransferView();
    }
}

function resetTransfer() {
    state.transfer.recipient = null;
    state.transfer.amount = "";
    state.transfer.idempotencyKey = null;
    state.transfer.keyRecipientId = null;
    state.transfer.keyAmount = null;
    state.transfer.status = "idle";
    state.transfer.result = null;
    state.transfer.error = null;
    els.transferAmount.value = "";
    updateTransferView();
    startRecipientSelection();
}

function createIdempotencyKey() {
    if (window.crypto && typeof window.crypto.randomUUID === "function") {
        return window.crypto.randomUUID();
    }
    if (window.crypto && typeof window.crypto.getRandomValues === "function") {
        const bytes = new Uint8Array(16);
        window.crypto.getRandomValues(bytes);
        return Array.from(bytes, (byte) => byte.toString(16).padStart(2, "0")).join("");
    }
    return `transfer-${Date.now()}-${Math.random().toString(36).slice(2, 12)}`;
}

async function refreshProfile() {
    const profile = await getProfile();
    state.profile = profile;
    renderProfile();
    renderContacts();
    updateTransferView();
    return profile;
}

function createDefinitionList(pairs) {
    const list = document.createElement("dl");
    list.className = "row mb-0";
    pairs.forEach(([label, value]) => {
        const term = document.createElement("dt");
        term.className = "col-sm-4";
        term.textContent = label;
        const description = document.createElement("dd");
        description.className = "col-sm-8 text-break mb-2";
        description.textContent = value || "—";
        list.append(term, description);
    });
    return list;
}

function createMessage(text, className) {
    const element = document.createElement("p");
    element.className = className || "text-muted mb-0";
    element.textContent = text;
    return element;
}

function showNotice(kind, text) {
    state.notice = { kind, text };
    renderNotice();
    clearTimeout(noticeTimer);
    noticeTimer = window.setTimeout(() => {
        state.notice = null;
        renderNotice();
    }, 8000);
}

function hideNotice() {
    state.notice = null;
    clearTimeout(noticeTimer);
    renderNotice();
}

function renderNotice() {
    if (!state.notice || state.view !== "app") {
        els.globalNotice.hidden = true;
        els.globalNoticeText.textContent = "";
        return;
    }
    const kindClass = state.notice.kind === "error"
        ? "alert-danger"
        : state.notice.kind === "success"
            ? "alert-success"
            : "alert-info";
    els.globalNotice.className = `alert ${kindClass} d-flex align-items-start gap-2`;
    els.globalNoticeText.textContent = state.notice.text;
    els.globalNotice.hidden = false;
}

init();
