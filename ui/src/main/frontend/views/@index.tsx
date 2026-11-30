import { Icon } from '@vaadin/react-components';
import {DashboardView} from "./Dashboard";
import type {ViewConfig} from "@vaadin/hilla-file-router/types.js";

export const config: ViewConfig = {
    title: 'Dashboard',
    loginRequired: false,
    menu: {
        order: 1,  // Show first in navigation
        icon: 'dashboard'  // Optional: add an icon
    }
};

export default function HomeView() {
    return (
        <DashboardView />
        // <div className="flex flex-col gap-m p-m">
        // {/*<div className="flex flex-col gap-v-l animate-in fade-in duration-500">*/}
        //     <header>
        //         <h2 className="text-xl font-bold">Dashboard Overview</h2>
        //         <p className="text-contrast-50">Welcome back! Here is what's happening today.</p>
        //     </header>
        //
        //     {/* Stats Grid */}
        //     <div className="grid grid-cols-1 md:grid-cols-3 gap-v-m">
        //         <StatCard title="Total Users" value="1,284" icon="users" color="text-primary" />
        //         <StatCard title="Active Signups" value="42" icon="plus" color="text-success" />
        //         <StatCard title="Pending Approvals" value="7" icon="clock" color="text-error" />
        //     </div>
        //
        //     {/* Recent Activity Table (Placeholder) */}
        //     <div className="bg-contrast-5 rounded-m p-v-m border border-contrast-10">
        //         <h3 className="px-v-m pb-v-s font-semibold">Recent Activity</h3>
        //         <div className="divide-y divide-contrast-10">
        //             <ActivityRow user="John Doe" action="Signed up" time="2 mins ago" />
        //             <ActivityRow user="Jane Smith" action="Updated profile" time="1 hour ago" />
        //             <ActivityRow user="Bob Wilson" action="Deleted account" time="3 hours ago" />
        //         </div>
        //     </div>
        // </div>
    );
}

// Helper Components for a cleaner dashboard
function StatCard({ title, value, color }: { title: string; value: string; color: string }) {
    return (
        <div className="p-v-m bg-base border border-contrast-10 rounded-m shadow-sm">
            <div className="text-s text-contrast-50">{title}</div>
            <div className={`text-xl font-bold ${color}`}>{value}</div>
        </div>
    );
}

function ActivityRow({ user, action, time }: { user: string; action: string; time: string }) {
    return (
        <div className="flex justify-between p-v-m text-s">
            <span><span className="font-medium">{user}</span> {action}</span>
            <span className="text-contrast-50">{time}</span>
        </div>
    );
}
