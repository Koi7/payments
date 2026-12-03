import { getToken } from "./state.js";

const CODE_MESSAGES = {
    INVALID_CREDENTIALS: "Неверный логин или пароль.",
    UNAUTHORIZED: "Сессия истекла. Войдите снова.",
    FORBIDDEN: "Недостаточно прав для этого действия.",
    SELF_TRANSFER: "Нельзя перевести деньги самому себе.",
    RECIPIENT_NOT_FOUND: "Получатель не найден.",
    INSUFFICIENT_FUNDS: "Недостаточно средств на счёте.",
    IDEMPOTENCY_KEY_REUSED: "Повторный запрос отличается от исходного. Обновите форму и попробуйте снова.",
    EMAIL_ALREADY_IN_USE: "Этот email уже используется.",
    PHONE_ALREADY_IN_USE: "Этот телефон уже используется.",
    LAST_EMAIL_REQUIRED: "Нельзя удалить последний email: у пользователя должен остаться хотя бы один.",
    LAST_PHONE_REQUIRED: "Нельзя удалить последний телефон: у пользователя должен остаться хотя бы один.",
    CONTACT_NOT_FOUND: "Контакт не найден. Обновите список и повторите действие.",
    VALIDATION_ERROR: "Проверьте заполнение полей.",
    NOT_FOUND: "Запрошенные данные не найдены.",
    CONFLICT: "Операция конфликтует с текущими данными.",
    METHOD_NOT_ALLOWED: "Действие недоступно.",
    INTERNAL_ERROR: "На сервере произошла ошибка. Попробуйте позже.",
    NETWORK_ERROR: "Не удалось связаться с сервером. Проверьте подключение и повторите попытку.",
    HTTP_ERROR: "Не удалось выполнить запрос.",
};

const FIELD_LABELS = {
    login: "Логин",
    password: "Пароль",
    email: "Email",
    phone: "Телефон",
    name: "Имя",
    dateOfBirth: "Дата рождения",
    amount: "Сумма",
    toUserId: "Получатель",
    page: "Страница",
    size: "Размер страницы",
};

let unauthorizedHandler = null;

export class ApiError extends Error {
    constructor(message, status = 0, code = "HTTP_ERROR", fieldErrors = []) {
        super(message);
        this.name = "ApiError";
        this.status = status;
        this.code = code;
        this.fieldErrors = Array.isArray(fieldErrors) ? fieldErrors : [];
        this.payload = null;
    }
}

export function onUnauthorized(handler) {
    unauthorizedHandler = typeof handler === "function" ? handler : null;
}

function defaultMessage(status) {
    if (status >= 500) {
        return CODE_MESSAGES.INTERNAL_ERROR;
    }
    if (status === 400) {
        return CODE_MESSAGES.VALIDATION_ERROR;
    }
    return CODE_MESSAGES.HTTP_ERROR;
}

async function request(path, options = {}) {
    const {
        method = "GET",
        body,
        headers = {},
        signal,
        auth = true,
        handleUnauthorized = true,
    } = options;

    const requestHeaders = new Headers(headers);
    requestHeaders.set("Accept", "application/json");
    if (body !== undefined) {
        requestHeaders.set("Content-Type", "application/json");
    }
    if (auth) {
        const token = getToken();
        if (token) {
            requestHeaders.set("Authorization", `Bearer ${token}`);
        }
    }

    let response;
    try {
        response = await fetch(path, {
            method,
            headers: requestHeaders,
            body: body === undefined ? undefined : JSON.stringify(body),
            signal,
            credentials: "same-origin",
        });
    } catch (error) {
        if (error.name === "AbortError") {
            throw error;
        }
        throw new ApiError(CODE_MESSAGES.NETWORK_ERROR, 0, "NETWORK_ERROR");
    }

    if (response.status === 401 && handleUnauthorized && unauthorizedHandler) {
        unauthorizedHandler();
    }

    if (response.status === 204) {
        return null;
    }

    const text = await response.text();
    let payload = null;
    if (text) {
        try {
            payload = JSON.parse(text);
        } catch (error) {
            payload = null;
        }
    }

    if (!response.ok) {
        const error = new ApiError(
            payload && payload.message ? payload.message : defaultMessage(response.status),
            response.status,
            payload && payload.code ? payload.code : "HTTP_ERROR",
            payload && payload.fieldErrors ? payload.fieldErrors : [],
        );
        error.payload = payload;
        throw error;
    }

    return payload;
}

export function login(loginValue, password) {
    return request("/api/v1/auth/login", {
        method: "POST",
        body: { login: loginValue, password },
        auth: false,
        handleUnauthorized: false,
    });
}

export function getProfile(options = {}) {
    return request("/api/v1/users/me", {
        handleUnauthorized: options.handleUnauthorized !== false,
    });
}

export function searchUsers(filters, signal) {
    const params = new URLSearchParams();
    if (filters.name) {
        params.set("name", filters.name);
    }
    if (filters.dateOfBirth) {
        params.set("dateOfBirth", filters.dateOfBirth);
    }
    if (filters.phone) {
        params.set("phone", filters.phone);
    }
    if (filters.email) {
        params.set("email", filters.email);
    }
    params.set("page", String(filters.page ?? 0));
    params.set("size", String(filters.size ?? 20));
    return request(`/api/v1/users?${params.toString()}`, { signal });
}

export function getPublicUser(userId) {
    return request(`/api/v1/users/${encodeURIComponent(userId)}`);
}

export function createTransfer(toUserId, amount, idempotencyKey) {
    return request("/api/v1/transfers", {
        method: "POST",
        body: { toUserId, amount },
        headers: { "Idempotency-Key": idempotencyKey },
    });
}

export function addEmail(email) {
    return request("/api/v1/users/me/emails", {
        method: "POST",
        body: { email },
    });
}

export function replaceEmail(contactId, email) {
    return request(`/api/v1/users/me/emails/${encodeURIComponent(contactId)}`, {
        method: "PUT",
        body: { email },
    });
}

export function deleteEmail(contactId) {
    return request(`/api/v1/users/me/emails/${encodeURIComponent(contactId)}`, {
        method: "DELETE",
    });
}

export function addPhone(phone) {
    return request("/api/v1/users/me/phones", {
        method: "POST",
        body: { phone },
    });
}

export function replacePhone(contactId, phone) {
    return request(`/api/v1/users/me/phones/${encodeURIComponent(contactId)}`, {
        method: "PUT",
        body: { phone },
    });
}

export function deletePhone(contactId) {
    return request(`/api/v1/users/me/phones/${encodeURIComponent(contactId)}`, {
        method: "DELETE",
    });
}

export function describeError(error) {
    if (!error) {
        return CODE_MESSAGES.HTTP_ERROR;
    }
    if (error instanceof ApiError) {
        if (CODE_MESSAGES[error.code]) {
            return CODE_MESSAGES[error.code];
        }
        if (error.status >= 500) {
            return CODE_MESSAGES.INTERNAL_ERROR;
        }
        return error.message || defaultMessage(error.status);
    }
    return error.message || CODE_MESSAGES.HTTP_ERROR;
}

function describeFieldError(fieldError) {
    const field = fieldError && fieldError.field ? fieldError.field : "поле";
    const label = FIELD_LABELS[field] || field;
    const serverMessage = fieldError && fieldError.message ? String(fieldError.message) : "";
    const hasRussianText = /[А-Яа-яЁё]/.test(serverMessage);
    return `Поле «${label}»: ${hasRussianText ? serverMessage : "проверьте значение"}.`;
}

export function describeErrorWithFields(error) {
    const text = describeError(error);
    if (!(error instanceof ApiError) || error.fieldErrors.length === 0) {
        return text;
    }
    const details = error.fieldErrors.slice(0, 3).map(describeFieldError).join(" ");
    return `${text} ${details}`;
}
