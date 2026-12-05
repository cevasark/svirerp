import { Component, inject, OnInit, signal, computed, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { toSignal } from '@angular/core/rxjs-interop';
import { MAT_DIALOG_DATA, MatDialogRef, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { CurrencyPipe } from '@angular/common';

import { RoomRentalService } from '../../../services/room-rental.service';
import { NotificationService } from '../../../../../core/services/notification.service';
import { RoomRental, RoomRentalPayment, RentalPaymentMethod } from '../../../../../core/models/domain.model';

/**
 * 'payment' records money received, split between the rental fee and the (separate, refundable) security deposit.
 * 'refund' records security deposit returned to the renter.
 * Neither mode changes the rental's status.
 */
export interface RentalPaymentDialogData {
  rental: RoomRental;
  mode: 'payment' | 'refund';
}

const PAYMENT_METHODS: { value: RentalPaymentMethod; label: string }[] = [
  { value: 'cash', label: 'Cash' },
  { value: 'check', label: 'Check' },
  { value: 'zelle', label: 'Zelle' },
  { value: 'card', label: 'Card' },
  { value: 'other', label: 'Other' },
];

function toIsoDate(d: Date = new Date()): string {
  const year = d.getFullYear();
  const month = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

const round2 = (n: number) => Math.round((n || 0) * 100) / 100;

@Component({
  selector: 'app-rental-payment-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    CurrencyPipe,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
    MatProgressSpinnerModule,
  ],
  template: `
    <h2 mat-dialog-title>{{ isRefund ? 'Refund Security Deposit' : 'Record Payment' }}</h2>

    <mat-dialog-content>
      <div class="rental-summary">
        <div class="summary-line">
          <span class="label">Event:</span>
          <strong>{{ data.rental.eventTitle }}</strong>
        </div>
        <div class="summary-line">
          <span class="label">Renter:</span>
          <span>{{ data.rental.renterPerson.firstName }} {{ data.rental.renterPerson.lastName }}</span>
        </div>
      </div>

      <form [formGroup]="form" class="payment-form">
        @if (!isRefund) {
          <!-- Rental fee -->
          <div class="bucket">
            <div class="bucket-head">
              <span class="bucket-title"><mat-icon inline>receipt_long</mat-icon> Toward rental fee</span>
              <span class="bucket-stats">
                Charged {{ data.rental.totalFee | currency }} ·
                Paid {{ feePaid | currency }} ·
                <strong>Remaining {{ feeRemaining | currency }}</strong>
              </span>
            </div>
            <mat-form-field appearance="outline" class="full-width" subscriptSizing="dynamic">
              <mat-label>Fee amount</mat-label>
              <span matTextPrefix>$&nbsp;</span>
              <input matInput type="number" step="0.01" min="0" formControlName="feeAmount" />
            </mat-form-field>
            @if (feeOver()) {
              <div class="over-warn"><mat-icon inline>info</mat-icon> More than the remaining fee ({{ feeRemaining | currency }}).</div>
            }
          </div>

          <!-- Security deposit -->
          <div class="bucket">
            <div class="bucket-head">
              <span class="bucket-title"><mat-icon inline>shield</mat-icon> Toward security deposit (refundable)</span>
              <span class="bucket-stats">
                Required {{ data.rental.depositAmount | currency }} ·
                Received {{ depositReceived | currency }} ·
                <strong>Remaining {{ depositRemaining | currency }}</strong>
              </span>
            </div>
            <mat-form-field appearance="outline" class="full-width" subscriptSizing="dynamic">
              <mat-label>Deposit amount</mat-label>
              <span matTextPrefix>$&nbsp;</span>
              <input matInput type="number" step="0.01" min="0" formControlName="depositAmount" />
            </mat-form-field>
            @if (depositOver()) {
              <div class="over-warn"><mat-icon inline>info</mat-icon> More than the remaining deposit ({{ depositRemaining | currency }}).</div>
            }
          </div>

          <div class="total-line">Total received: <strong>{{ totalEntered() | currency }}</strong></div>
        } @else {
          <div class="bucket">
            <div class="bucket-head">
              <span class="bucket-title"><mat-icon inline>shield</mat-icon> Security deposit</span>
              <span class="bucket-stats">
                Received {{ depositReceived | currency }} ·
                Refunded {{ depositRefunded | currency }} ·
                <strong>Held {{ depositHeld | currency }}</strong>
              </span>
            </div>
            <mat-form-field appearance="outline" class="full-width" subscriptSizing="dynamic">
              <mat-label>Refund amount</mat-label>
              <span matTextPrefix>$&nbsp;</span>
              <input matInput type="number" step="0.01" min="0" formControlName="refundAmount" />
            </mat-form-field>
            @if (refundOver()) {
              <div class="over-error"><mat-icon inline>error</mat-icon> Cannot refund more than is held ({{ depositHeld | currency }}).</div>
            } @else if (keptAmount() > 0) {
              <div class="over-warn"><mat-icon inline>info</mat-icon> {{ keptAmount() | currency }} of the deposit will be kept (e.g. for damages).</div>
            }
          </div>
        }

        <div class="form-row">
          <mat-form-field appearance="outline" class="flex-1">
            <mat-label>{{ isRefund ? 'Refund date' : 'Payment date' }}</mat-label>
            <input matInput type="date" formControlName="paymentDate" />
            @if (form.controls.paymentDate.invalid && form.controls.paymentDate.touched) {
              <mat-error>Date is required</mat-error>
            }
          </mat-form-field>

          <mat-form-field appearance="outline" class="flex-1">
            <mat-label>Method</mat-label>
            <mat-select formControlName="paymentMethod">
              @for (m of paymentMethods; track m.value) {
                <mat-option [value]="m.value">{{ m.label }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
        </div>

        <mat-form-field appearance="outline" class="full-width">
          <mat-label>Notes (optional)</mat-label>
          <textarea matInput formControlName="notes" rows="2" maxlength="500"
                    [placeholder]="isRefund ? 'e.g., $50 kept for cleaning' : 'e.g., Zelle confirmation #'"></textarea>
        </mat-form-field>
      </form>
    </mat-dialog-content>

    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Cancel</button>
      <button mat-flat-button color="primary" [disabled]="saving() || !canSave()" (click)="save()">
        @if (saving()) {
          <mat-progress-spinner diameter="18" mode="indeterminate" />
        } @else {
          {{ isRefund ? 'Save Refund' : 'Save Payment' }}
        }
      </button>
    </mat-dialog-actions>
  `,
  styles: [`
    .rental-summary {
      background: #f8fafc;
      border: 1px solid rgba(0,0,0,.08);
      border-radius: 8px;
      padding: 10px 14px;
      margin-bottom: 14px;
    }
    .summary-line { display: flex; gap: 8px; font-size: .95rem; margin-bottom: 2px; }
    .summary-line .label { color: rgba(0,0,0,.6); width: 60px; }
    .payment-form { display: flex; flex-direction: column; gap: 8px; padding-top: 4px; }
    .bucket {
      border: 1px solid rgba(0,0,0,.1);
      border-radius: 8px;
      padding: 10px 12px;
      display: flex;
      flex-direction: column;
      gap: 6px;
    }
    .bucket-head { display: flex; flex-direction: column; gap: 2px; }
    .bucket-title { font-weight: 600; display: flex; align-items: center; gap: 4px; }
    .bucket-stats { font-size: .82rem; color: rgba(0,0,0,.6); }
    .over-warn, .over-error { font-size: .8rem; display: flex; align-items: center; gap: 4px; }
    .over-warn { color: #b45309; }
    .over-error { color: #b91c1c; }
    .total-line { text-align: right; font-size: .9rem; margin: 2px 4px 6px; }
    .form-row { display: flex; gap: 12px; }
    .flex-1 { flex: 1; }
    .full-width { width: 100%; }
  `],
})
export class RentalPaymentDialogComponent implements OnInit {
  private fb = inject(FormBuilder);
  private rentalService = inject(RoomRentalService);
  private notifications = inject(NotificationService);
  private dialogRef = inject(MatDialogRef<RentalPaymentDialogComponent>);
  readonly data = inject<RentalPaymentDialogData>(MAT_DIALOG_DATA);

  readonly isRefund = this.data.mode === 'refund';
  readonly paymentMethods = PAYMENT_METHODS;
  saving = signal(false);

  readonly feePaid = round2(this.data.rental.feePaid ?? 0);
  readonly depositReceived = round2(this.data.rental.depositReceived ?? 0);
  readonly depositRefunded = round2(this.data.rental.depositRefunded ?? 0);
  readonly feeRemaining = Math.max(0, round2(this.data.rental.totalFee - this.feePaid));
  readonly depositRemaining = Math.max(0, round2(this.data.rental.depositAmount - this.depositReceived));
  readonly depositHeld = Math.max(0, round2(this.depositReceived - this.depositRefunded));

  form = this.fb.nonNullable.group({
    feeAmount: [0, [Validators.min(0)]],
    depositAmount: [0, [Validators.min(0)]],
    refundAmount: [0, [Validators.min(0)]],
    paymentDate: [toIsoDate(), Validators.required],
    paymentMethod: ['cash' as RentalPaymentMethod, Validators.required],
    notes: [''],
  });

  private values = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });

  totalEntered = computed(() => round2((this.values().feeAmount || 0) + (this.values().depositAmount || 0)));
  feeOver = computed(() => round2(this.values().feeAmount || 0) > this.feeRemaining);
  depositOver = computed(() => round2(this.values().depositAmount || 0) > this.depositRemaining);
  refundOver = computed(() => round2(this.values().refundAmount || 0) > this.depositHeld);
  keptAmount = computed(() => Math.max(0, round2(this.depositHeld - (this.values().refundAmount || 0))));

  canSave = computed(() => {
    if (this.isRefund) {
      const r = this.values().refundAmount || 0;
      return r > 0 && !this.refundOver();
    }
    return (this.values().feeAmount || 0) >= 0 && (this.values().depositAmount || 0) >= 0 && this.totalEntered() > 0;
  });

  ngOnInit(): void {
    this.form.patchValue({
      feeAmount: this.feeRemaining,
      depositAmount: this.depositRemaining,
      refundAmount: this.depositHeld,
    });
  }

  save(): void {
    if (this.form.invalid || !this.canSave()) {
      this.form.markAllAsTouched();
      return;
    }
    const val = this.form.getRawValue();
    const common = {
      paidDate: val.paymentDate,
      paymentMethod: val.paymentMethod,
      notes: val.notes.trim() || undefined,
    };

    const payments: RoomRentalPayment[] = [];
    if (this.isRefund) {
      payments.push({ ...common, paymentType: 'deposit_refund', amount: round2(val.refundAmount) });
    } else {
      if (val.feeAmount > 0) payments.push({ ...common, paymentType: 'fee', amount: round2(val.feeAmount) });
      if (val.depositAmount > 0) payments.push({ ...common, paymentType: 'deposit', amount: round2(val.depositAmount) });
    }

    this.saving.set(true);
    this.rentalService.addPayments(this.data.rental.id, payments).subscribe({
      next: saved => {
        this.notifications.success(this.isRefund ? 'Deposit refund recorded.' : 'Payment recorded.');
        this.dialogRef.close(saved);
      },
      error: () => this.saving.set(false),
    });
  }
}
