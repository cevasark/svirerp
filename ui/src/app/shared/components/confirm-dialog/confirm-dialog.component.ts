import { Component, inject, ChangeDetectionStrategy } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';

export interface ConfirmDialogData {
  title: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  /**
   * Look of the confirm button. 'danger' (default, red) is for destructive actions such as
   * delete or cancel; 'primary' (soft blue) is for positive actions such as confirming a booking.
   */
  tone?: 'danger' | 'primary';
}

@Component({
  selector: 'app-confirm-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatDialogModule, MatButtonModule],
  template: `
    <h2 mat-dialog-title>{{ data.title }}</h2>
    <mat-dialog-content>{{ data.message }}</mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button [mat-dialog-close]="false">
        {{ data.cancelLabel ?? 'Cancel' }}
      </button>
      @if (data.tone === 'primary') {
        <button mat-flat-button class="soft-blue-btn" [mat-dialog-close]="true">
          {{ data.confirmLabel ?? 'Confirm' }}
        </button>
      } @else {
        <button mat-flat-button color="warn" [mat-dialog-close]="true">
          {{ data.confirmLabel ?? 'Confirm' }}
        </button>
      }
    </mat-dialog-actions>
  `,
  styles: [`
    .soft-blue-btn {
      --mat-button-filled-container-color: #dbeafe;
      --mat-button-filled-label-text-color: #1d4ed8;
      --mdc-filled-button-container-color: #dbeafe;
      --mdc-filled-button-label-text-color: #1d4ed8;
      background-color: #dbeafe;
      color: #1d4ed8;
      font-weight: 600;
    }
    .soft-blue-btn:hover {
      background-color: #bfdbfe;
    }
  `],
})
export class ConfirmDialogComponent {
  data = inject<ConfirmDialogData>(MAT_DIALOG_DATA);
}
