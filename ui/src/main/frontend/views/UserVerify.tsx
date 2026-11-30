import type {ViewConfig} from '@vaadin/hilla-file-router/types.js';
import {TextField, Notification, Button } from '@vaadin/react-components';
import {UserEndpoint} from "../generated/endpoints";
import {useEffect, useState} from "react";
import {useNavigate, useSearchParams} from "react-router";

export const config: ViewConfig = {
    title: 'User verify',
    loginRequired: false,
};

const startedTokens = new Set<string>();

export default function UserVerify() {
    const navigate = useNavigate();
    const [params] = useSearchParams();
    const [token, setToken] = useState(params.get("token") ?? "");
    const [isSubmitting, setIsSubmitting] = useState(false);

    const submitToken = async (rawToken: string) => {
        setIsSubmitting(true);
        try {
            await UserEndpoint.verify(rawToken);
            Notification.show("Verify successful!", { theme: "success" });
            navigate("/UserLogin");
        } catch (error) {
            startedTokens.delete(rawToken);
            const message = error instanceof Error ? error.message : String(error);
            Notification.show("Verify failed: " + message, { theme: "error" });
        } finally {
            setIsSubmitting(false);
        }
    };

    useEffect(() => {
        const queryToken = params.get("token");
        if (!queryToken || startedTokens.has(queryToken)) {
            return;
        }
        startedTokens.add(queryToken);
        setToken(queryToken);
        void submitToken(queryToken);
    }, [params]);

    return (
        <div className="flex flex-col gap-4">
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
                onClick={() => void submitToken(token)}
                disabled={isSubmitting || token.length === 0}
                className="w-s lumo-border-primary"
            >{isSubmitting ? "Verifying..." : "Verify"}
            </Button>
        </div>
    );
}
