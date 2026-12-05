import { Component, ChangeDetectionStrategy } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MatTabsModule } from '@angular/material/tabs';

@Component({
  selector: 'app-settings-shell',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, RouterLinkActive, RouterOutlet, MatTabsModule],
  template: `
    <nav mat-tab-nav-bar [tabPanel]="tabPanel" class="settings-tabs">
      <a mat-tab-link routerLink="organization" routerLinkActive #orgActive="routerLinkActive"
         [active]="orgActive.isActive">
        Organization
      </a>
      <a mat-tab-link routerLink="users" routerLinkActive #usersActive="routerLinkActive"
         [active]="usersActive.isActive">
        Users
      </a>
      <a mat-tab-link routerLink="google" routerLinkActive #googleActive="routerLinkActive"
         [active]="googleActive.isActive">
        Google
      </a>
      <a mat-tab-link routerLink="stripe" routerLinkActive #stripeActive="routerLinkActive"
         [active]="stripeActive.isActive">
        Stripe
      </a>
      <a mat-tab-link routerLink="zeffy" routerLinkActive #zeffyActive="routerLinkActive"
         [active]="zeffyActive.isActive">
        Zeffy
      </a>
    </nav>
    <mat-tab-nav-panel #tabPanel>
      <router-outlet />
    </mat-tab-nav-panel>
  `,
  styles: [`
    .settings-tabs { margin-bottom: 8px; }
  `],
})
export class SettingsShellComponent {}
