import { AppLayout, DrawerToggle, ProgressBar, SideNav, SideNavItem } from '@vaadin/react-components';
import { createMenuItems, useViewConfig } from '@vaadin/hilla-file-router/runtime.js';
import { Suspense, useEffect } from 'react';
import { Outlet, useLocation, useNavigate } from 'react-router';
import { Signal, signal, effect } from '@vaadin/hilla-react-signals';

const vaadin = window.Vaadin as {
    documentTitleSignal: Signal<string>;
};
vaadin.documentTitleSignal = signal('');
effect(() => {
    document.title = vaadin.documentTitleSignal.value;
});

export default function MainLayout() {
    const currentTitle = useViewConfig()?.title ?? 'My App';
    const navigate = useNavigate();
    const location = useLocation();

    useEffect(() => {
        vaadin.documentTitleSignal.value = currentTitle;
    });

    return (
        <AppLayout primarySection="drawer">
            <div slot="drawer" className="flex flex-col justify-between h-full p-m">
                <header className="flex flex-col gap-m">
                    <h1 className="text-l m-0">API Gateway</h1>
                    <SideNav onNavigate={({ path }) => navigate(path!)} location={location}>
                        {createMenuItems().map(({ to, title }) => (
                            <SideNavItem path={to} key={to}>
                                {title}
                            </SideNavItem>
                        ))}
                    </SideNav>
                </header>
            </div>

            <DrawerToggle slot="navbar" aria-label="Menu toggle"></DrawerToggle>
            <h2 slot="navbar" className="text-l m-0">
                {vaadin.documentTitleSignal}
            </h2>

            <Suspense fallback={<ProgressBar indeterminate className="m-0" />}>
                {/* Add top padding so content is not covered by AppLayout navbar/drawer */}
                <section className="view pt-16 px-4 md:pl-64">
                    <Outlet />
                </section>
            </Suspense>
        </AppLayout>
    );
}
