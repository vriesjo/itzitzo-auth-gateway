import {ViewConfig} from "@vaadin/hilla-file-router/types.js";
import {Button, Notification, PasswordField, TextField} from "@vaadin/react-components";
import {useForm} from "@vaadin/hilla-react-form";
import UserSignupRecordModel from "../generated/nl/itzitzo/auth/gateway/UserSignupRecordModel";
import {UserEndpoint} from "../generated/endpoints";
import UserSignupRecord from "../generated/nl/itzitzo/auth/gateway/UserSignupRecord";
import {useNavigate} from "react-router";
import {storeCsrfToken} from "../authSession";

export const config: ViewConfig = {
    title: 'User login',
    loginRequired: false,
};

interface UserLoginProps {
    user?: UserSignupRecord | null;
    onSubmit?: (user: UserSignupRecord) => Promise<void>;
}

export default function UserLogin({onSubmit}: UserLoginProps) {
    const navigate = useNavigate();

    const {field, model, submit} = useForm(UserSignupRecordModel, {
        onSubmit: async (values) => {
            try {
                if (onSubmit) {
                    await onSubmit(values);
                    return;
                }
                const response = await UserEndpoint.login(values);
                if (response?.csrfToken) {
                    storeCsrfToken(response.csrfToken);
                }
                Notification.show("Login successful!", { theme: "success" });
                navigate("/");
            } catch (error) {
                const message = error instanceof Error ? error.message : String(error);
                Notification.show("Login failed: " + message, { theme: "error" });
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
        </div>
    );
}
