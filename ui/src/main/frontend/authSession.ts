export const CSRF_TOKEN_KEY = "csrfToken";

export function readCsrfToken(): string | null {
    return sessionStorage.getItem(CSRF_TOKEN_KEY);
}

export function storeCsrfToken(token: string) {
    sessionStorage.setItem(CSRF_TOKEN_KEY, token);
}

export function clearCsrfToken() {
    sessionStorage.removeItem(CSRF_TOKEN_KEY);
}
