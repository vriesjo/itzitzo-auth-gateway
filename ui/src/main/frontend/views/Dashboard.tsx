import {Icon} from '@vaadin/react-components';
import {ViewConfig} from "@vaadin/hilla-file-router/types.js";
import {useEffect, useState} from "react";
import {UserEndpoint} from "../generated/endpoints";
import UserSummaryResponse from "../generated/nl/itzitzo/auth/gateway/UserSummaryResponse";
import UserResponse from "../generated/nl/itzitzo/auth/gateway/UserResponse";

export const config: ViewConfig = {
    title: 'Hidden Page',
    menu: {
        exclude: true
    },
};

export function DashboardView() {
    const [summary, setSummary] = useState<UserSummaryResponse>();
    const [users, setUsers] = useState<UserResponse[]>([]);

    useEffect(() => {
        UserEndpoint.getUserSummary().then(setSummary);
        UserEndpoint.getUsers().then((userList) => {
            if (userList) {
                setUsers(userList.filter((user): user is UserResponse => user !== undefined));
            }
        });
    }, []);

    return (
        // Add top spacing and responsive left padding to avoid overlapping the drawer
        <div className="flex flex-col gap-4">
            <header>
                <p className="text-base text-gray-700 mt-2">Below is an overview of your application's user metrics.</p>
            </header>

            {/* Stats Grid */}
            <div className="grid grid-cols-1 md:grid-cols-3 gap-v-m">
                <StatCard title="Active users" value={summary?.activeUsers?.toString() ?? "0"} icon="users"
                          color="text-primary"/>
                <StatCard title="Unverified signups" value={summary?.expiredSignups?.toString() ?? "0"} icon="plus"
                          color="text-success"/>
            </div>

            {/* Recent Activity Table (Placeholder) */}
            <h3 className="px-v-m pb-v-s">Recent Activity</h3>
            <div className="bg-contrast-5 rounded-m p-v-m border border-contrast-10">
                <div className="divide-y divide-contrast-20">
                    {users.map((user) => (
                        <ActivityRow user={user.email ?? "Unknown"} action={user.verified } time="Just now"
                                     key={user.userId}/>
                    ))}
                </div>
            </div>
        </div>
    );
}

// Helper Components for a cleaner dashboard
function StatCard({title, value, color, icon}: { title: string; value: string; color: string; icon?: string }) {
    return (
        <div className="p-v-m bg-base border border-contrast-10 rounded-m shadow-sm">
            <div className="text-m">{title}</div>
            <div className={`text-xl font-bold ${color} flex items-center gap-s`}>
                {icon && <Icon icon={icon}/>}
                <span>{value}</span>
            </div>
        </div>
    );
}

function ActivityRow({user, action, time}: { user: string; action: boolean; time: string }) {
    return (
        <div className="flex justify-between p-v-l text-s">
            <span><span className="font-medium">{user}:  </span> {action == true ? 'verified their email' : 'is unverified'}</span>
            <span className="text-contrast-50">{time}</span>
        </div>
    );
}

function UserRow({userId, email, verified}: { userId: string; email: string; verified: boolean }) {
    return (
        <div className="flex justify-between items-center p-v-l text-l">
            <div className="flex flex-col">
                <span className="font-medium">{email}</span>
                <span className="text-s text-contrast-50">ID: {userId}</span>
            </div>
            <div className="flex items-center gap-s">
                <span className={`px-v-s py-v-xs rounded-s text-xs font-medium ${
                    verified
                        ? 'bg-success text-success-contrast'
                        : 'bg-warning text-warning-contrast'
                }`}>
                    {verified ? 'Verified' : 'Unverified'}
                </span>
            </div>
        </div>
    );
}
