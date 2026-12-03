const TOKEN_KEY = "banking.demo.token";

export function getToken() {
    try {
        return sessionStorage.getItem(TOKEN_KEY);
    } catch (error) {
        return null;
    }
}

export function saveToken(token) {
    try {
        sessionStorage.setItem(TOKEN_KEY, token);
    } catch (error) {
        // Интерфейс продолжает работать на текущей странице, когда хранилище недоступно.
    }
}

export function clearSession() {
    try {
        sessionStorage.removeItem(TOKEN_KEY);
    } catch (error) {
        // Больше очищать нечего.
    }
}

export function createInitialState() {
    return {
        view: "login",
        session: null,
        profile: null,
        activeTab: "profile",
        notice: null,
        search: {
            filters: {
                name: "",
                dateOfBirth: "",
                phone: "",
                email: "",
            },
            items: [],
            page: 0,
            size: 20,
            totalElements: 0,
            totalPages: 0,
            first: true,
            last: true,
            status: "idle",
            error: null,
            selecting: false,
        },
        contacts: {
            type: "email",
            mode: "add",
            contactId: null,
            value: "",
            status: "idle",
            fieldErrors: {},
        },
        transfer: {
            recipient: null,
            amount: "",
            idempotencyKey: null,
            keyRecipientId: null,
            keyAmount: null,
            status: "idle",
            result: null,
            error: null,
        },
    };
}
