import { adminUrl } from './e2e/db-url.js';

describe('e2e test database', () => {
  it('drops and makes only a mealbook test database', () => {
    expect(adminUrl('postgres://mealbook@localhost:5434/mealbook_test')).toEqual({
      admin: 'postgres://mealbook@localhost:5434/postgres',
      name: 'mealbook_test',
    });
  });

  it("refuses another project's database, even a test one", () => {
    expect(() => adminUrl('postgres://u@localhost:5433/otherapp_test')).toThrow(/Refusing to drop "otherapp_test"/);
    expect(() => adminUrl('postgres://u@localhost:5433/test')).toThrow(/Refusing/);
    expect(() => adminUrl('postgres://mealbook@localhost:5434/mealbook')).toThrow(/Refusing/);
  });
});
