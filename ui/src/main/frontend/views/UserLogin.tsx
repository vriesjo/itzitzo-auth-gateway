import {ViewConfig} from "@vaadin/hilla-file-router/types.js";
import {Button, Notification, PasswordField, TextField} from "@vaadin/react-components";
import {useForm} from "@vaadin/hilla-react-form";
import UserSignupRecordModel from "../generated/nl/itzitzo/auth/gateway/UserSignupRecordModel";
import {UserEndpoint} from "../generated/endpoints";
import {useState} from "react";
import LoginResponse from "../generated/nl/itzitzo/auth/gateway/LoginResponse";
import UserSignupRecord from "../generated/nl/itzitzo/auth/gateway/UserSignupRecord";

export const config: ViewConfig = {
    title: 'User login',
};

interface UserLoginProps {
    user?: UserSignupRecord | null;
    onSubmit?: (user: UserSignupRecord) => Promise<void>;
}

export default function UserLogin({user, onSubmit}: UserLoginProps) {
    const [done, setDone] = useState(false);
    const [loginResponse, setLoginResponse] = useState<LoginResponse | null>(null);

    const {field, model, submit} = useForm(UserSignupRecordModel, {
        onSubmit: async (values) => {
            if (onSubmit) {
                await onSubmit(values);
            } else {
                UserEndpoint.login(values)
                    .then(response => {
                        setLoginResponse(response ?? null);
                        setDone(true);
                        Notification.show("Login successful!", { theme: "success" });
                    })
                    .catch(error => {
                        Notification.show("Login failed: " + error.message, { theme: "error" });
                    });
            }
        },
    });

    return (
        <div className="flex flex-col gap-4">
            <header>
                <p className="text-lg text-gray-700 mt-1">Please log in to your account.</p>
            </header>

            <TextField
                label="Email"
                placeholder="Enter your email address"
                className="max-w-screen-md lumo-border-primary"
                {...field(model.email)}
            />

            <PasswordField
                label="Password"
                placeholder="Enter your password"
                className="max-w-screen-md lumo-border-primary"
                {...field(model.password)}
            />

            <Button
                theme="primary"
                className="w-s lumo-border-primary"
                onClick={submit}
            >Log In
            </Button>

            {loginResponse?.csrfToken && (
                <p className="text-sm text-gray-600">CSRF token: {loginResponse.csrfToken}</p>
            )}

        </div>
    );
}
