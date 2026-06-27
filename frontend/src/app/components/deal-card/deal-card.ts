import { Component, input } from '@angular/core';
import { Deal } from '../../models/deal';
import { CentsToEurosPipe } from '../../pipes/cents-to-euros';

@Component({
  selector: 'app-deal-card',
  standalone: true,
  imports: [CentsToEurosPipe],
  templateUrl: './deal-card.html',
  styleUrl: './deal-card.scss',
})
export class DealCard {
  readonly deal = input.required<Deal>();
}
