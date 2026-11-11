import type {ViewConfig} from '@vaadin/hilla-file-router/types.js';
import {TextField, PasswordField, Notification, Button } from '@vaadin/react-components';
import {useForm} from '@vaadin/hilla-react-form';

import UserSignupRecordModel from '../generated/nl/itzitzo/auth/gateway/UserSignupRecordModel';
import UserSignupRecord from '../generated/nl/itzitzo/auth/gateway/UserSignupRecord';
import {UserEndpoint} from "../generated/endpoints";
import {useState} from "react";

export const config: ViewConfig = {
    title: 'User verify',
};

interface UserVerifyProps {
    user?: UserSignupRecord | null;
    onSubmit?: (user: UserSignupRecord) => Promise<void>;
}

export default function UserSignup({user, onSubmit}: UserVerifyProps) {
    const [done, setDone] = useState(false);
    const [isSubmitting, setIsSubmitting] = useState(false);

    const {field, model, submit} = useForm(UserSignupRecordModel, {
        onSubmit: async (values) => {
            setIsSubmitting(true);
            try {
                if (onSubmit) {
                    await onSubmit(values);
                } else {
                    await UserEndpoint.verify(values);
                }
                setDone(true);
                Notification.show("Verify successful!", { theme: "success" });
            } catch (error) {
                const message = error instanceof Error ? error.message : String(error);
                Notification.show("Verify failed: " + message, { theme: "error" });
            } finally {
                setIsSubmitting(false);
            }
        },
    });

    // if (done) {
    //     return <h1>Thank you for signing up!</h1>;
    // }

    return (
        /* Use a div instead of a form to avoid browser default submit behavior */
        // Use Tailwind spacing and a responsive left padding to avoid overlapping the AppLayout drawer
        // add top margin so content is not hidden behind AppLayout navbar/drawer
        <div className="flex flex-col gap-4">
            { done && <h1 className="text-2xl text-gray-800">Thank you for signing up!</h1> }

            <header>
                {/* Use Tailwind utilities for size and color so text is visible against the background */}
                <p className="text-lg text-gray-700 mt-1">It will only take a minute to create your account.</p>
            </header>

            {/*<p className="text-lg text-gray-700 mt-1">It will sds only take a minute to create your account.</p>*/}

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
            {/*</div>*/}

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
