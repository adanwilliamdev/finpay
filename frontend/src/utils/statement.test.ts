import { toCsv } from './statement';

it('neutralises formulas typed in a description but keeps negative amounts numeric', () => {
  const csv = toCsv(['a'], [['d', 'id', 't', '-10,00', 's', '=HYPERLINK("x")']]);
  expect(csv).toContain('"-10,00"');
  expect(csv).toContain(`"'=HYPERLINK(""x"")"`);
});
