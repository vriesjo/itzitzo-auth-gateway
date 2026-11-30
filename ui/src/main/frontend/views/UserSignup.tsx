import type {ViewConfig} from '@vaadin/hilla-file-router/types.js';
import {TextField, PasswordField, Notification, Button } from '@vaadin/react-components';
import {useForm} from '@vaadin/hilla-react-form';

import UserSignupRecordModel from '../generated/nl/itzitzo/auth/gateway/UserSignupRecordModel';
import UserSignupRecord from '../generated/nl/itzitzo/auth/gateway/UserSignupRecord';
import {UserEndpoint} from "../generated/endpoints";
import {useState} from "react";
import {useNavigate} from "react-router";

export const config: ViewConfig = {
    title: 'User signup',
    loginRequired: false,
};

interface UserSignupProps {
    user?: UserSignupRecord | null;
    onSubmit?: (user: UserSignupRecord) => Promise<void>;
}

function tokenFromRedirect(redirectUrl: string | null | undefined): string | null {
    if (!redirectUrl) {
        return null;
    }
    const queryIndex = redirectUrl.indexOf("?");
    const query = queryIndex >= 0 ? redirectUrl.substring(queryIndex + 1) : "";
    return new URLSearchParams(query).get("token");
}

export default function UserSignup({onSubmit}: UserSignupProps) {
    const navigate = useNavigate();
    const [done, setDone] = useState(false);

    const {field, model, submit} = useForm(UserSignupRecordModel, {
        onSubmit: async (values) => {
            try {
                if (onSubmit) {
                    await onSubmit(values);
                    setDone(true);
                    Notification.show("Signup successful!", { theme: "success" });
                    return;
                }
                const response = await UserEndpoint.signup(values);
                const token = tokenFromRedirect(response?.redirectUrl);
                if (!token) {
                    Notification.show("Signup failed: no verification token", { theme: "error" });
                    return;
                }
                Notification.show("Signup successful!", { theme: "success" });
                navigate(`/UserVerify?token=${encodeURIComponent(token)}`);
            } catch (error) {
                const message = error instanceof Error ? error.message : String(error);
                Notification.show("Signup failed: " + message, { theme: "error" });
            }
        },
    });

    return (
        <div className="flex flex-col gap-4">
            { done && <h1 className="text-2xl text-gray-800">Thank you for signing up!</h1> }

            <header>
                <p className="text-lg text-gray-700 mt-1">It will only take a minute to create your account.</p>
            </header>

            <TextField
                label="Email"
                placeholder="Enter a valid email address"
                className="max-w-screen-md lumo-border-primary"
                {...field(model.email)}
            />

            <PasswordField
                label="Password"
                placeholder="Enter a strong password"
                className="max-w-screen-md lumo-border-primary"
                {...field(model.password)}
            />

            <Button
                theme="primary"
                onClick={submit}
                className="w-s lumo-border-primary"
            > Signup
            </Button>
        </div>
    );
}
