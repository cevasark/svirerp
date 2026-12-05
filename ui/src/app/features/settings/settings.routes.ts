import { Routes } from '@angular/router';

export const settingsRoutes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/settings-shell/settings-shell.component').then(
        m => m.SettingsShellComponent,
      ),
    children: [
      { path: '', redirectTo: 'organization', pathMatch: 'full' },
      {
        path: 'organization',
        loadComponent: () =>
          import('./pages/organization-settings/organization-settings.component').then(
            m => m.OrganizationSettingsComponent,
          ),
      },
      {
        path: 'users',
        loadComponent: () =>
          import('./pages/user-settings/user-settings.component').then(
            m => m.UserSettingsComponent,
          ),
      },
      {
        path: 'google',
        loadComponent: () =>
          import('./pages/google-shell/google-shell.component').then(
            m => m.GoogleShellComponent,
          ),
        children: [
          { path: '', redirectTo: 'login', pathMatch: 'full' },
          {
            path: 'login',
            loadComponent: () =>
              import('./pages/settings-page/settings-page.component').then(
                m => m.SettingsPageComponent,
              ),
          },
          {
            path: 'gmail',
            loadComponent: () =>
              import('./pages/gmail-settings/gmail-settings.component').then(
                m => m.GmailSettingsComponent,
              ),
          },
          {
            path: 'calendar',
            loadComponent: () =>
              import('./pages/calendar-settings/calendar-settings.component').then(
                m => m.CalendarSettingsComponent,
              ),
          },
        ],
      },
      {
        path: 'stripe',
        loadComponent: () =>
          import('./pages/stripe-settings/stripe-settings.component').then(
            m => m.StripeSettingsComponent,
          ),
      },
      {
        path: 'zeffy',
        loadComponent: () =>
          import('./pages/zeffy-settings/zeffy-settings.component').then(
            m => m.ZeffySettingsComponent,
          ),
      },
    ],
  },
];
