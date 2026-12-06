import { TestBed } from '@angular/core/testing';

import { InfrastructureRequest } from './infrastructure-request';

describe('InfrastructureRequest', () => {
  let service: InfrastructureRequest;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(InfrastructureRequest);
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });
});
