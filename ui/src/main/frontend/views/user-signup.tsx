import type { ViewConfig } from '@vaadin/hilla-file-router/types.js';
// 1. Change your import to the React version
import { TextField } from '@vaadin/react-components/TextField.js';

export const config: ViewConfig = {
    title: 'UserSignup',
};

export default function UserSignup() {
    return (
        <div className="flex flex-col">
            <h1>User signup</h1>
            {/* 2. Use the PascalCase component name */}
            <TextField label="First Name" className="custom-width" />
        </div>
    );
}
