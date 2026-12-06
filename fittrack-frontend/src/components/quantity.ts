import type { Directive } from 'vue'

const acceptedValues = new WeakMap<HTMLInputElement, string>()

function validate(input: HTMLInputElement, message?: string) {
  const value = input.value
  const decimal = input.inputMode === 'decimal'
  const format = decimal ? /^\d+(?:[.,]\d{1,2})?$/ : /^\d+$/
  const number = Number(value.replace(',', '.'))
  const min = Number(input.getAttribute('min') ?? 0)
  const max = Number(input.getAttribute('max') ?? Number.MAX_SAFE_INTEGER)
  input.setCustomValidity(value === '' || format.test(value) && number >= min && number <= max ? '' : message || 'Invalid quantity')
}

export const vQuantity: Directive<HTMLInputElement, string | undefined> = {
  mounted(input, binding) {
    acceptedValues.set(input, input.value)
    input.addEventListener('input', () => {
      const editing = input.inputMode === 'decimal' ? /^(?:\d+(?:[.,]\d{0,2})?)?$/ : /^\d*$/
      if (editing.test(input.value)) {
        const accepted = input.value.replace(',', '.')
        acceptedValues.set(input, accepted)
        if (input.value !== accepted) input.value = accepted
      } else {
        input.value = acceptedValues.get(input) ?? ''
      }
      validate(input, binding.value)
    }, { capture: true })
    validate(input, binding.value)
  },
  updated(input, binding) {
    acceptedValues.set(input, input.value)
    validate(input, binding.value)
  },
}
