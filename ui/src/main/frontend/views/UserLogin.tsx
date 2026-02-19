import {ViewConfig} from "@vaadin/hilla-file-router/types.js";
import {Button, Notification, PasswordField, TextField} from "@vaadin/react-components";
import {useForm} from "@vaadin/hilla-react-form";
import UserSignupRecordModel from "../generated/nl/itzitzo/auth/gateway/UserSignupRecordModel";
import {UserEndpoint} from "../generated/endpoints";
import {useState} from "react";
import LoginResponse from "../generated/nl/itzitzo/auth/gateway/LoginResponse";

export const config: ViewConfig = {
    title: 'User login',
};

export default function UserLogin() {
    const [loginResponse, setLoginResponse] = useState<LoginResponse | null>(null);
    const {field, model, submit} = useForm(UserSignupRecordModel, {
        onSubmit: async (values) => {
            UserEndpoint.login(values)
                .then( value => setLoginResponse(value ?? null))
                .catch( error => {
                Notification.show("Login faileddd: " + error.message, { theme: "error" });
            });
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

            {loginResponse && (
                <p className="text-sm text-gray-600">Response: {JSON.stringify(loginResponse)}</p>
            )}

        </div>
    );
}
