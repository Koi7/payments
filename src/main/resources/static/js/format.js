const moneyFormatter = new Intl.NumberFormat("ru-RU", {
    style: "currency",
    currency: "RUB",
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
});

const dateTimeFormatter = new Intl.DateTimeFormat("ru-RU", {
    dateStyle: "short",
    timeStyle: "short",
});

export function formatMoney(value) {
    if (value === null || value === undefined || value === "") {
        return "—";
    }
    const number = Number(value);
    if (!Number.isFinite(number)) {
        return "—";
    }
    return moneyFormatter.format(number);
}

export function formatDateTime(value) {
    if (!value) {
        return "—";
    }
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) {
        return String(value);
    }
    return dateTimeFormatter.format(date);
}

export function normalizeAmount(rawValue) {
    const cleaned = String(rawValue ?? "").trim().replace(",", ".");
    if (cleaned === "") {
        return "";
    }
    const number = Number(cleaned);
    if (!Number.isFinite(number)) {
        return "";
    }
    return number.toFixed(2);
}

export function joinValues(values, selector) {
    if (!Array.isArray(values) || values.length === 0) {
        return "—";
    }
    return values.map(selector).filter(Boolean).join(", ");
}
