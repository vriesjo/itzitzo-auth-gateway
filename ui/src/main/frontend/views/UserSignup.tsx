import type {ViewConfig} from '@vaadin/hilla-file-router/types.js';
import {TextField, PasswordField, Notification, Button } from '@vaadin/react-components';
import {useForm} from '@vaadin/hilla-react-form';

import UserSignupRecordModel from '../generated/nl/itzitzo/auth/gateway/UserSignupRecordModel';
import UserSignupRecord from '../generated/nl/itzitzo/auth/gateway/UserSignupRecord';
import {UserEndpoint} from "../generated/endpoints";
import {useState} from "react";

export const config: ViewConfig = {
    title: 'User signup',
};

interface UserSignupProps {
    user?: UserSignupRecord | null;
    onSubmit?: (user: UserSignupRecord) => Promise<void>;
}

export default function UserSignup({user, onSubmit}: UserSignupProps) {
    const [done, setDone] = useState(false);

    const {field, model, submit} = useForm(UserSignupRecordModel, {
        onSubmit: async (values) => {
            // try {
                // Use the prop onSubmit if it exists, otherwise use internal call
                if (onSubmit) {
                    await onSubmit(values);
                } else {
                    await UserEndpoint.signup(values);
                }
                setDone(true);
                Notification.show("Signup successful!", { theme: "success" });
            // } catch (e) {
            //     // If save fails, errors stay visible because we don't setDone(true)
            //     Notification.show("Signup failed", { theme: "error" });
            // }
        },
    });

    if (done) {
        return <h1>Thank you for signing up!</h1>;
    }

    return (
        /* Use a div instead of a form to avoid browser default submit behavior */
        <div className="flex flex-col gap-m p-m">
            <header>
                <p className="text-l text-contrast-50">It will only take a minute to create your account.</p>
            </header>

            <TextField
                label="Email"
                placeholder="Enter a valid email address"
                className="max-w-screen-md lumo-border-primary"
                {...field(model.email)}
            />

            {/*<div className="flex flex-col gap-m p-l max-w-sm mx-auto">*/}
            {/*<div className="grid grid-cols-1 md:grid-cols-4 gap-8">*/}
            <PasswordField
                label="Password"
                placeholder="Enter a strong password"
                className="max-w-screen-md lumo-border-primary"
                {...field(model.password)}
            />
            {/*</div>*/}

            <Button
                theme="primary"
                onClick={submit}
                className="w-s lumo-border-primary"
            > Signup
            </Button>
        </div>
    );
}
