import type {ViewConfig} from '@vaadin/hilla-file-router/types.js';
import {TextField, Notification, Button } from '@vaadin/react-components';
import {UserEndpoint} from "../generated/endpoints";
import {useState} from "react";

export const config: ViewConfig = {
    title: 'User verify',
};

export default function UserVerify() {
    const [token, setToken] = useState("");
    const [done, setDone] = useState(false);
    const [redirectUrl, setRedirectUrl] = useState<string | null>(null);
    const [isSubmitting, setIsSubmitting] = useState(false);

    const submit = async () => {
        setIsSubmitting(true);
        try {
            const response = await UserEndpoint.verify(token);
            setRedirectUrl(response?.redirectUrl ?? "/gateway/login");
            setDone(true);
            Notification.show("Verify successful!", { theme: "success" });
        } catch (error) {
            const message = error instanceof Error ? error.message : String(error);
            Notification.show("Verify failed: " + message, { theme: "error" });
        } finally {
            setIsSubmitting(false);
        }
    };

    return (
        <div className="flex flex-col gap-4">
            { done && <h1 className="text-2xl text-gray-800">Account verified.</h1> }
            { redirectUrl && <p className="text-sm text-gray-600">Continue at {redirectUrl}</p> }

            <header>
                <p className="text-lg text-gray-700 mt-1">Paste the token from the signup link.</p>
            </header>

            <TextField
                label="Verification token"
                placeholder="Token"
                className="max-w-screen-md lumo-border-primary"
                value={token}
                onChange={(event) => setToken(event.target.value)}
            />

            <Button
                theme="primary"
                onClick={submit}
                disabled={isSubmitting}
                className="w-s lumo-border-primary"
            >{isSubmitting ? "Verifying..." : "Verify"}
            </Button>
        </div>
    );
}
