import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MatTabsModule } from '@angular/material/tabs';

import { PageHeaderComponent } from '../../../../shared/components/page-header/page-header.component';

/**
 * Same layout as the Zeffy settings page — one page header, sub-tabs beneath it — but the
 * sub-tabs are routed (not a mat-tab-group) because the Gmail and Calendar OAuth callbacks
 * redirect back to /settings/google/gmail and /settings/google/calendar.
 */
@Component({
  selector: 'app-google-shell',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, RouterLinkActive, RouterOutlet, MatTabsModule, PageHeaderComponent],
  template: `
    <div class="page-container">
      <app-page-header title="Google Credentials Configuration"
        subtitle="OAuth clients and client secrets for Login, Gmail, and Calendar" />

      <nav mat-tab-nav-bar [tabPanel]="tabPanel" mat-stretch-tabs="false" class="google-tabs">
        <a mat-tab-link routerLink="login" routerLinkActive #loginActive="routerLinkActive"
           [active]="loginActive.isActive">Login</a>
        <a mat-tab-link routerLink="gmail" routerLinkActive #gmailActive="routerLinkActive"
           [active]="gmailActive.isActive">Gmail</a>
        <a mat-tab-link routerLink="calendar" routerLinkActive #calendarActive="routerLinkActive"
           [active]="calendarActive.isActive">Calendar</a>
      </nav>
      <mat-tab-nav-panel #tabPanel>
        <router-outlet />
      </mat-tab-nav-panel>
    </div>
  `,
  styles: [`
    .google-tabs { margin-top: 8px; }
  `],
})
export class GoogleShellComponent {}
